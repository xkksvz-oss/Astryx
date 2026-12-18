#!/usr/bin/env python3
"""Inject the ASTRYX embedded HUD runtime into a user-supplied ARM64 Minecraft APK.

The tool does not download, bundle, or publish Minecraft. It only processes a
local APK supplied by the user, adds ASTRYX's own DEX/native payload, rebuilds,
and signs a test copy with a user-controlled key.
"""
from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ANDROID_NS = "http://schemas.android.com/apk/res/android"
PROVIDER = "com.afterdarkz.astrx.runtime.AstryxBootstrapProvider"
NATIVE_ENTRY = "lib/arm64-v8a/libastryx_runtime.so"
NATIVE_LIBRARIES = (
    NATIVE_ENTRY,
    "lib/arm64-v8a/libpreloader.so",
    "lib/arm64-v8a/libc++_shared.so",
)
MODULE_ASSET = "assets/astryx/ASTRYX.levipack"
LIBCXX_ENTRY = "lib/arm64-v8a/libc++_shared.so"
DEX_RE = re.compile(r"^classes(?:(\d+))?\.dex$")


def run(command: list[str], *, label: str) -> None:
    print(f"[ASTRYX] {label}")
    try:
        subprocess.run(command, check=True)
    except FileNotFoundError as exc:
        raise RuntimeError(f"Required tool not found: {command[0]}") from exc
    except subprocess.CalledProcessError as exc:
        raise RuntimeError(f"{label} failed with exit code {exc.returncode}") from exc


def find_sdk_tool(name: str) -> str:
    for env_name in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        sdk = os.environ.get(env_name)
        if not sdk:
            continue
        build_tools = Path(sdk) / "build-tools"
        if build_tools.is_dir():
            versions = sorted((p for p in build_tools.iterdir() if p.is_dir()),
                              key=lambda p: tuple(int(x) for x in re.findall(r"\d+", p.name)))
            for version in reversed(versions):
                candidate = version / name
                if candidate.is_file():
                    return str(candidate)
    found = shutil.which(name)
    if found:
        return found
    raise RuntimeError(
        f"Cannot find {name}; install Android SDK build-tools or add it to PATH"
    )


def read_runtime(runtime_zip: Path) -> tuple[list[tuple[str, bytes]], dict[str, bytes], bytes]:
    with zipfile.ZipFile(runtime_zip) as archive:
        if archive.testzip() is not None:
            raise RuntimeError("Runtime payload ZIP is corrupt")
        manifest = __import__("json").loads(archive.read("runtime-manifest.json"))
        if manifest.get("provider") != PROVIDER or manifest.get("abi") != "arm64-v8a":
            raise RuntimeError("Runtime package manifest is not a supported ASTRYX ARM64 payload")
        if manifest.get("native_modules") != "BedrockTools HUD/visual allowlist":
            raise RuntimeError("Runtime package does not contain the approved native module set")
        if manifest.get("minecraft_version") != "1.26.60.4":
            raise RuntimeError("This runtime is pinned to Minecraft Bedrock 1.26.60.4")
        dex = sorted(
            (name, archive.read(name))
            for name in archive.namelist()
            if DEX_RE.fullmatch(name)
        )
        if not dex:
            raise RuntimeError("Runtime package contains no DEX files")
        libraries: dict[str, bytes] = {}
        for entry in NATIVE_LIBRARIES:
            try:
                data = archive.read(entry)
            except KeyError as error:
                raise RuntimeError(f"Required native library is missing: {entry}") from error
            if len(data) < 4096 or data[:4] != b"\x7fELF" or int.from_bytes(data[18:20], "little") != 183:
                raise RuntimeError(f"Native library is missing or not AArch64: {entry}")
            libraries[entry] = data
        try:
            module_pack = archive.read(MODULE_ASSET)
        except KeyError as error:
            raise RuntimeError("Embedded BedrockTools module pack is missing") from error
        with zipfile.ZipFile(__import__("io").BytesIO(module_pack)) as package:
            if package.testzip() is not None:
                raise RuntimeError("Embedded BedrockTools module package is corrupt")
            module_manifest = __import__("json").loads(package.read("manifest.json"))
            if module_manifest.get("type") != "preload-native" or module_manifest.get("entry") != "libBedrockTools.so":
                raise RuntimeError("Embedded native module manifest is invalid")
            if module_manifest.get("minecraft_versions") != ["1.26.60.4"]:
                raise RuntimeError("Native modules are not pinned to Minecraft 1.26.60.4")
            if "libBedrockTools.so" not in package.namelist():
                raise RuntimeError("BedrockTools native entry library is missing")
        if not any(b"AstryxBootstrapProvider" in data for _, data in dex):
            raise RuntimeError("ASTRYX bootstrap class is missing from runtime DEX")
        return dex, libraries, module_pack


def add_provider(manifest_path: Path, expected_package: str) -> str:
    ET.register_namespace("android", ANDROID_NS)
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    package = root.get("package", "")
    if package != expected_package:
        raise RuntimeError(
            f"Expected package {expected_package!r}, found {package!r}. "
            "This build is only configured for the official Bedrock Android package ID."
        )
    app = root.find("application")
    if app is None:
        raise RuntimeError("Decoded AndroidManifest.xml has no application element")

    name_attr = f"{{{ANDROID_NS}}}name"
    authority_attr = f"{{{ANDROID_NS}}}authorities"
    exported_attr = f"{{{ANDROID_NS}}}exported"
    init_order_attr = f"{{{ANDROID_NS}}}initOrder"
    authority = package + ".astryx.bootstrap"

    for provider in app.findall("provider"):
        if provider.get(name_attr) == PROVIDER:
            if provider.get(authority_attr) != authority:
                raise RuntimeError("A conflicting ASTRYX bootstrap provider already exists")
            return package
        if provider.get(authority_attr) == authority:
            raise RuntimeError("The ASTRYX provider authority is already used by another provider")

    node = ET.Element("provider")
    node.set(name_attr, PROVIDER)
    node.set(authority_attr, authority)
    node.set(exported_attr, "false")
    node.set(init_order_attr, "100")
    app.insert(0, node)
    tree.write(manifest_path, encoding="utf-8", xml_declaration=True)
    return package


def dex_number(name: str) -> int:
    match = DEX_RE.fullmatch(name)
    if not match:
        return 0
    return int(match.group(1) or "1")


def merge_payload(unsigned_apk: Path, output_apk: Path,
                  dex_files: list[tuple[str, bytes]], libraries: dict[str, bytes],
                  module_pack: bytes) -> None:
    with zipfile.ZipFile(unsigned_apk, "r") as source:
        names = source.namelist()
        existing_dex = [dex_number(n) for n in names if DEX_RE.fullmatch(n)]
        if not existing_dex:
            raise RuntimeError("Rebuilt APK contains no classes.dex")
        collisions = set(NATIVE_LIBRARIES) & set(names)
        unexpected = sorted(collisions - {LIBCXX_ENTRY})
        if unexpected:
            raise RuntimeError("Minecraft APK already contains ASTRYX native library paths: " + ", ".join(unexpected))
        if LIBCXX_ENTRY in names:
            existing_libcxx = source.read(LIBCXX_ENTRY)
            if len(existing_libcxx) < 4096 or existing_libcxx[:4] != b"\\x7fELF" or int.from_bytes(existing_libcxx[18:20], "little") != 183:
                raise RuntimeError("Minecraft APK's existing libc++_shared.so is not a valid ARM64 ELF")
        if MODULE_ASSET in names:
            raise RuntimeError("Minecraft APK already contains the ASTRYX native module asset")
        next_dex = max(existing_dex) + 1

        with zipfile.ZipFile(output_apk, "w") as target:
            for info in source.infolist():
                upper = info.filename.upper()
                if upper.startswith("META-INF/") and upper.endswith((".RSA", ".DSA", ".EC", ".SF")):
                    continue
                if upper == "META-INF/MANIFEST.MF":
                    continue
                target.writestr(info, source.read(info.filename))

            for index, (_, data) in enumerate(dex_files):
                name = "classes.dex" if next_dex == 1 else f"classes{next_dex}.dex"
                target.writestr(name, data, compress_type=zipfile.ZIP_DEFLATED)
                next_dex += 1

            for entry, data in libraries.items():
                # Keep Minecraft's own ARM64 libc++ runtime when it already has one.
                # The C++ ABI is stable; replacing the game's runtime can break unrelated native code.
                if entry == LIBCXX_ENTRY and entry in names:
                    continue
                target.writestr(entry, data, compress_type=zipfile.ZIP_STORED)
            target.writestr(MODULE_ASSET, module_pack, compress_type=zipfile.ZIP_DEFLATED)


def ensure_keystore(path: Path, alias: str, password: str) -> None:
    if path.exists():
        return
    keytool = shutil.which("keytool")
    if not keytool:
        raise RuntimeError("keytool is not installed; install a JDK 17 or newer")
    run([
        keytool, "-genkeypair", "-noprompt",
        "-keystore", str(path),
        "-storepass", password,
        "-keypass", password,
        "-alias", alias,
        "-dname", "CN=ASTRYX Test Build, O=Afterdarkz1, C=MX",
        "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
    ], label="Create local ASTRYX test-signing key")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Build a test copy of Minecraft with the ASTRYX in-process HUD runtime"
    )
    parser.add_argument("--base", required=True, type=Path,
                        help="Local, monolithic ARM64 Minecraft APK")
    parser.add_argument("--runtime", required=True, type=Path,
                        help="ASTRYX-embedded-runtime.zip from the CI artifact")
    parser.add_argument("--output", required=True, type=Path,
                        help="Output path for the patched, signed APK")
    parser.add_argument("--expected-package", default="com.mojang.minecraftpe")
    parser.add_argument("--apktool", default="apktool")
    parser.add_argument("--zipalign", default=None)
    parser.add_argument("--apksigner", default=None)
    parser.add_argument("--keystore", type=Path, default=None,
                        help="Existing test keystore; generated locally if omitted")
    parser.add_argument("--key-alias", default="astryx-test")
    parser.add_argument("--keystore-password", default=os.environ.get(
        "ASTRYX_KEYSTORE_PASSWORD", "astryx-test-only"))
    args = parser.parse_args()

    base = args.base.resolve()
    runtime_zip = args.runtime.resolve()
    output = args.output.resolve()
    for item in (base, runtime_zip):
        if not item.is_file():
            raise RuntimeError(f"Input file does not exist: {item}")
    if base == output:
        raise RuntimeError("Output APK must not overwrite the supplied base APK")
    output.parent.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(base) as archive:
        if archive.testzip() is not None:
            raise RuntimeError("Base APK ZIP is corrupt")
        names = archive.namelist()
        if "AndroidManifest.xml" not in names or "classes.dex" not in names:
            raise RuntimeError("Input must be a complete, monolithic APK")
        if not any(n.startswith("lib/arm64-v8a/") and n.endswith(".so") for n in names):
            raise RuntimeError("Input APK does not contain ARM64 native libraries")

    dex_files, libraries, module_pack = read_runtime(runtime_zip)
    apktool = shutil.which(args.apktool)
    if not apktool:
        raise RuntimeError(f"apktool executable not found: {args.apktool}")
    zipalign = args.zipalign or find_sdk_tool("zipalign")
    apksigner = args.apksigner or find_sdk_tool("apksigner")

    with tempfile.TemporaryDirectory(prefix="astryx-embed-") as temp_name:
        temp = Path(temp_name)
        decoded = temp / "decoded"
        rebuilt = temp / "rebuilt-unsigned.apk"
        merged = temp / "merged-unsigned.apk"
        aligned = temp / "aligned.apk"

        run([apktool, "d", "-f", str(base), "-o", str(decoded)],
            label="Decode user-supplied Minecraft APK")
        package = add_provider(decoded / "AndroidManifest.xml", args.expected_package)
        run([apktool, "b", str(decoded), "-o", str(rebuilt)],
            label="Rebuild APK with in-process provider registration")
        merge_payload(rebuilt, merged, dex_files, libraries, module_pack)

        keystore = args.keystore.resolve() if args.keystore else output.with_suffix(".keystore")
        ensure_keystore(keystore, args.key_alias, args.keystore_password)
        run([zipalign, "-f", "-p", "4", str(merged), str(aligned)],
            label="Align patched APK")
        run([
            apksigner, "sign", "--ks", str(keystore),
            "--ks-key-alias", args.key_alias,
            "--ks-pass", "pass:" + args.keystore_password,
            "--key-pass", "pass:" + args.keystore_password,
            "--out", str(output), str(aligned),
        ], label="Sign ASTRYX test APK")
        run([apksigner, "verify", "--verbose", str(output)],
            label="Verify APK signature")

    print()
    print(f"Created: {output}")
    print(f"Package ID: {package}")
    print(f"Signing key: {args.keystore.resolve() if args.keystore else output.with_suffix('.keystore')}")
    print("The original APK was not modified.")
    print("WARNING: this test APK has a different signature from Google Play.")
    print("Android will not install it as an update over the signed Play Store app.")
    print("Back up Minecraft worlds before any uninstall/reinstall. No uninstall was performed.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (RuntimeError, OSError, zipfile.BadZipFile, ET.ParseError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
