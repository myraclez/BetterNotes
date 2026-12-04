# M0-T12 · Open-source licenses in Settings

Settings → About → Open source licenses lists the shipped components from `THIRD_PARTY_NOTICES.md`.
The settings module packages the original notices directly from `third_party/licenses/`. The app reads
only the selected component's files, on the injected I/O dispatcher. AndroidX and Kotlin share the
Apache 2.0 text. Dragonbox and libjpeg-turbo each show both of their source files in one scrollable view.

The tablet and phone screenshot tests open the list from About, read the packaged text, and return using
in-app or system Back. They also check that the second libjpeg-turbo text is reachable and that the
FreeType copyright symbol is decoded correctly. `assembleDebug`, `check`, `:app:verifyRoborazziDebug`,
and `assembleRelease` passed. The unsigned release APK is 11.78 MB and contains all 23 license files,
each byte-for-byte identical to its source. A physical phone or tablet was not connected.
