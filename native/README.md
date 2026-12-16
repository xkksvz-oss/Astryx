# ASTRYX native runtime work

This directory contains the first native-module build path for ASTRYX. It is
not a standalone Minecraft launcher yet.

## Native module source

The build pins the open-source BedrockTools tree at:

- Repository: https://github.com/QYCottage/BedrockTools
- Commit: `4e44324d215987e1bef5cbe249151c844b678d1d`
- License: MIT (the package embeds the original notice)
- Author credit: RadiantByte

The preparation script keeps a reviewed allowlist of visual/HUD modules and
removes registrations for player automation, inventory automation, and other
nonessential modules. The first required native controls are Armor HUD,
Keystrokes, Ping Counter, Tab List, and Zoom.

## Compatibility

This pinned source declares Minecraft Bedrock `1.26.7x.x`. It must not be
loaded on `1.26.60.4` or another version outside that family. The 1.26.60
runtime needs a separate version-specific build and validation of its native
signatures/offsets before it can be enabled.

## Important runtime constraint

A `.mcmod` file is a native mod package, not an APK and not a launcher. It
needs a compatible Android host which loads Preloader in the Minecraft game
process. The existing ASTRYX shell currently launches the official Minecraft
app externally; that launch path cannot load an in-process native module.

The standalone ASTRYX launcher migration is therefore a separate required
stage. No native module should be marked as working until it has been enabled
and visually/functionally checked in the intended Bedrock build on-device.
