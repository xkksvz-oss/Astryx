from __future__ import annotations

import os
import re
import sys
import time
from html.parser import HTMLParser
from pathlib import Path

import requests

BASE_URL = "https://xboxgamertag.com/search/{}"
USER_AGENT = (
    "Mozilla/5.0 (compatible; AstryxGamertagShortlist/1.0; "
    "+https://github.com/xkksvz-oss/Astryx)"
)
REQUEST_TIMEOUT = (10, 20)
DELAY_BETWEEN_REQUESTS = 3
BATCH_SIZE = 25
BATCH_PAUSE_SECONDS = 60
MAX_CANDIDATES = 50


class TextExtractor(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.parts: list[str] = []

    def handle_data(self, data: str) -> None:
        self.parts.append(data)

    def text(self) -> str:
        return re.sub(r"\\s+", " ", " ".join(self.parts)).strip()


def load_candidates(path: Path) -> list[str]:
    if not path.is_file():
        raise FileNotFoundError(f"No existe el archivo de candidatos: {path}")

    candidates: list[str] = []
    seen: set[str] = set()

    for line_number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        tag = raw.strip().upper()
        if not tag or tag.startswith("#"):
            continue
        if len(tag) != 3 or not tag.isalpha() or not tag.isascii():
            print(f"[SKIP] Línea {line_number}: {raw!r} no es una etiqueta de 3 letras A-Z.")
            continue
        if tag not in seen:
            seen.add(tag)
            candidates.append(tag)

    if not candidates:
        raise ValueError("La lista no contiene candidatos válidos.")
    if len(candidates) > MAX_CANDIDATES:
        raise ValueError(f"El límite de esta ejecución es {MAX_CANDIDATES} candidatos.")

    return candidates


def classify_page(html: str) -> str:
    parser = TextExtractor()
    parser.feed(html)
    body = parser.text().casefold()

    # Esta es la señal que busca la versión original del checker.
    # Es un indicio de un sitio externo, no una confirmación de Microsoft.
    if (
        "gamertag doesn't exist" in body
        or "gamertag does not exist" in body
        or "gamertag is available" in body
    ):
        return "POSSIBLY_AVAILABLE"

    if "unavailable" in body or "already taken" in body:
        return "TAKEN"

    return "UNKNOWN"


def write_output(name: str, value: str) -> None:
    output_path = os.environ.get("GITHUB_OUTPUT")
    if output_path:
        with open(output_path, "a", encoding="utf-8") as output:
            output.write(f"{name}={value}\n")


def main() -> int:
    root = Path(__file__).resolve().parent
    candidates = load_candidates(root / "candidates.txt")
    results_path = Path("gamertag-monitor-results.txt")
    found_tag = ""
    checked = 0
    lines = [
        "ASTRYX | Monitor de Gamertags de 3 letras",
        "Fuente: xboxgamertag.com (tercero, no Microsoft)",
        "",
    ]

    session = requests.Session()
    session.headers.update({
        "User-Agent": USER_AGENT,
        "Accept": "text/html,application/xhtml+xml",
        "Accept-Language": "en-US,en;q=0.8",
    })

    try:
        for index, tag in enumerate(candidates, 1):
            url = BASE_URL.format(tag.lower())
            print(f"[{index}/{len(candidates)}] Revisando {tag} ...", flush=True)

            try:
                response = session.get(url, timeout=REQUEST_TIMEOUT)
            except requests.RequestException as exc:
                message = f"[ERROR] {tag}: {type(exc).__name__}: {exc}"
                print(message, flush=True)
                lines.append(message)
                break

            if response.status_code in (403, 429):
                message = (
                    f"[STOP] El sitio respondió HTTP {response.status_code}. "
                    "Se detuvo la consulta para respetar sus límites."
                )
                print(message, flush=True)
                lines.append(message)
                break

            if response.status_code >= 500:
                message = f"[STOP] Error del servidor: HTTP {response.status_code}."
                print(message, flush=True)
                lines.append(message)
                break

            if response.status_code != 200:
                status = f"HTTP_{response.status_code}"
            else:
                status = classify_page(response.text)

            checked += 1
            line = f"{tag}: {status} (HTTP {response.status_code})"
            print(line, flush=True)
            lines.append(line)

            if status == "POSSIBLY_AVAILABLE":
                found_tag = tag
                lines.append("")
                lines.append(
                    "Aviso: verificar manualmente en Xbox/Microsoft antes de intentar "
                    "cambiar el Gamertag."
                )
                break

            if index < len(candidates):
                time.sleep(DELAY_BETWEEN_REQUESTS)

            if index % BATCH_SIZE == 0 and index < len(candidates):
                print(
                    f"[PAUSA] {BATCH_PAUSE_SECONDS} segundos después de "
                    f"{index} consultas.",
                    flush=True,
                )
                time.sleep(BATCH_PAUSE_SECONDS)

    finally:
        session.close()

    lines.extend(["", f"Consultas completadas: {checked}"])
    if found_tag:
        lines.append(f"POSIBLE DISPONIBLE: {found_tag}")
        write_output("found_tag", found_tag)
    else:
        lines.append("No se encontró un candidato confirmado por la señal del sitio.")
        write_output("found_tag", "")

    results_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines), flush=True)
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"[FATAL] {type(exc).__name__}: {exc}", file=sys.stderr, flush=True)
        raise
