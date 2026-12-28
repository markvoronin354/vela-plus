# Fork rules

This is a personal fork of Vela. `CLAUDE.md` is the upstream maintainer's file and stays unedited so
merges are clean. Where the two disagree, this file wins.

## Rules

1. The goal is a fully custom front end on Google Maps' data and services. Core features never
   patch, hook or depend on the official Google Maps app. Road reports, which do, stay an optional
   extra that nothing else relies on.
2. Settings apply live, with no app restart.
3. New visuals read their colors and shapes from the shared theme, never a hardcoded color in a
   screen.
4. Fork code goes in its own files. An edit to an upstream file is kept small and marked `fork`.
5. Debug builds are the default, on the phone too. The release build and its `VerifyError` check
   happen only when the user asks for a release APK.
6. Fork changes are documented in `fork/README.md` only.
7. Google sign-in is allowed.
8. The maintainer's process does not apply (list below).
9. These parts of `CLAUDE.md` still apply: Traps, Location hygiene, Keys (never commit one), the
   `MapScreen` size limits (add nothing to it), and never uninstalling the app from the phone.

## Dropped from CLAUDE.md

- "Docs go in the same commit": no updates to `SPEC.md`, `FEATURES.md`, `ROADMAP.md` or the book,
  and no `Docs:` lines.
- "The repository explains itself" and "Say who is talking": branches need not be pushed, and
  reviews need not be posted.
- "What Vela never does": the ban on accounts only.
- "Build": the rule that a phone gets release builds only, and building a release after each
  `MapScreen` edit.
- "Releases", "The other releases are the download backend" and "GitHub Pages is one artifact".
- "Remote settings": signing and pushing `calibration.json`. The app keeps fetching upstream's
  signed copy, which is how fixes for Google's changes arrive. Do not switch that off.
- "Testing on a phone": putting the simulated location back on Davis. Restore what was there.
