# Third-party notices

BetterNotes itself is licensed under the Apache License 2.0 (see `LICENSE` and `NOTICE`). The app uses the
components below. Their licenses stay with them.

## Shipped inside the app

| Component | License | Notes |
| --- | --- | --- |
| [PDFium](https://pdfium.googlesource.com/pdfium/) | BSD-3-Clause | Native PDF engine (decision 0012), loaded on first use. |
| [pdfium-binaries](https://github.com/bblanchon/pdfium-binaries) by Benoit Blanchon | MIT | The prebuilt PDFium library the build downloads (release `chromium/8138`, checked by SHA-256 in `pdf/build.gradle.kts`). |
| Libraries linked into PDFium | see `third_party/licenses/pdfium/` | One file per component: abseil, AGG, FreeType, HarfBuzz, ICU, Little CMS, libjpeg-turbo, OpenJPEG, libpng, zlib and others. |
| AndroidX: Compose, Activity, Lifecycle, Core, SplashScreen, Room, WorkManager, Ink, Input | Apache-2.0 | Versions in `gradle/libs.versions.toml`. |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization | Apache-2.0 | |

The license texts for PDFium and its bundled libraries are copied unchanged from the pdfium-binaries release into
`third_party/licenses/`. The same folder contains the full Apache 2.0 text shared by AndroidX and Kotlin.
These notices are available offline in the app under **Settings → About → Open source licenses**.

## Used to build and test, not shipped

| Component | License |
| --- | --- |
| Robolectric | MIT |
| Roborazzi | Apache-2.0 |
| JUnit 4 | EPL-1.0 |
| AndroidX Test | Apache-2.0 |
| Android Gradle Plugin, Gradle wrapper | Apache-2.0 |
| ktlint | MIT |
| Detekt | Apache-2.0 |

## Not in the repository

- **Inter** (SIL Open Font License 1.1) is the planned app font. It is not bundled yet (task M0-T4b).
- The design artboards in `docs/design/artboards/` load fonts from Google Fonts when you open them in a browser.
  The fonts are not redistributed here.
- `tools/handwriting/` evaluates recognition models on public datasets that you download yourself. Models and data
  have their own licenses (some datasets are for non-commercial research only) and are never committed.
