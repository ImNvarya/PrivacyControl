# PrivacyControl

Privacy control for any Android ROM: tracker blocking,
IP hiding and location spoofing, inspired by /e/OS
Advanced Privacy.

## Features (planned)
- [ ] Tracker blocking (per-app, local VPN)
- [ ] Hide IP (Tor / WireGuard)
- [ ] Fake location (manual / random / real)

## Install methods
- APK: works on any ROM (limited features)
- Magisk module: installs as a privileged system app
- ROM patches: for LineageOS-based ROMs

## Project structure
- app/ Kotlin app
- core/ shared logic
- magisk-module/ flashable module
- rom-patches/ framework patches
- docs/ guides and threat model

## Status
Early development. Contributions welcome.

## License
GPL-3.0
