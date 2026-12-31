# Minimal CarPlay release workflow

- During testing, distribute requested versions through GitHub Releases, not just a branch push. Check the build, signature and secret exclusions. Include the signed APK, QR code and update metadata, then verify the download and updater metadata.
- The owner handles runtime testing on the TQ9. Do not run emulator or device tests or wait for runtime results before a requested release unless the owner explicitly asks.
- The owner will switch the repository to private when ready. Do not change visibility on their behalf. Consider Google Drive or other distribution channels only after that transition.
- Never publish credentials, unlock files, signing keys or unencrypted private APKs. Keep the update signing certificate and package ID `th.tq.car` consistent.
- Distinguish emulator runs from TQ9 hardware checks, live Google Maps from turn-by-turn navigation, and simulated quota from account-wide usage.
