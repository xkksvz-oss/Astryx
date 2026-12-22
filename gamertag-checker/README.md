# Bedrock Gamertag Checker

Small, responsive, standalone web tool for reviewing candidate Minecraft Bedrock / Xbox gamertags.

## What it does

- Checks a requested local length range of 1–13 characters.
- Performs a conservative local character/spacing check.
- Supports a list of up to 100 candidates, one per line.
- Sends no candidate names to a third-party server.
- Links to Xbox's own gamertag-change page for the authoritative availability check.

## Important limitation: availability

This project does **not** claim that a syntactically valid name is available. Xbox's public documentation describes gamertag formats and account flows, but this project has no supported, anonymous availability API to call.

An archived community checker uses the gamertag reservation endpoint, but its own README requires an Xbox authorization value and a reservationId. That is not a safe public integration contract. This project deliberately does not ask users to extract session tokens, inspect app traffic, paste credentials, or use undocumented account calls.

For definitive availability, open the official Xbox page and enter the candidate while signed in. Xbox itself must show the final result.

## Analysis of the uploaded checker

A static analysis of the supplied `!GamertagsChecker (1).exe` is documented in [SOURCE_ANALYSIS.md](./SOURCE_ANALYSIS.md). It queries the independent XboxGamertag profile-search site and infers whether a public profile exists; it does not call Microsoft's reservation system. XboxGamertag's current terms prohibit scraping in bulk or by automated means, so this project does not reproduce that traffic pattern.

## Rules are account-dependent

This tool intentionally labels its check as a **basic local format check**, not a full Microsoft policy validator. The user's requested 1–13 character range is a project setting, not a claim that every Xbox account can register every length. Xbox's current documentation distinguishes classic and modern gamertags, and the 2026 Xbox Insider preview describes a 15-character option for certain unique gamertags.

References:

- Modern gamertags — Microsoft GDK: https://learn.microsoft.com/en-us/gaming/gdk/docs/services/fundamentals/identity/user-profile/gamertags/live-modern-gamertags-definition
- Xbox Insider gamertag expansion — Xbox Wire, June 24, 2026: https://news.xbox.com/en-us/2026/06/24/xbox-insiders-august-2026-console-features/
- Archived community checker and its credential requirements: https://github.com/EthanC/Gamertag

## Run

Open index.html in a modern browser, or publish this folder as a static site. No build step, package manager, backend, or environment variables are required.

## Privacy

The page performs validation locally in the browser. It does not store names, send them to an API, or handle Microsoft login credentials.
