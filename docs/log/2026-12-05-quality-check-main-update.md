# M0-T3b Quality checks after updating onto main

After merging `main` (`bcca22a`), ktlint and Detekt rejected code that landed after the branch's baseline.

- Newer files are fixed in code: ktlint format on those files only, then hand fixes for the Detekt findings.
  `PdfPaperBackground.kt` is renamed to `PdfPaperDrawing.kt` to match its interface.
- `EditorController.kt`, `PdfNavigation.kt`, `PdfNavigationTest.kt` and `ImportChoices.kt` had existing findings
  that only moved lines. Their ktlint baseline entries now point to the new lines (115 moved), and 16 entries
  for lines that changed or went away are removed. No entry was added.
- ktlint baseline: 3,441 entries before, 3,425 after. Detekt baseline: 564, unchanged. Rules are unchanged.

`./gradlew check :app:verifyRoborazziDebug` passed on Windows with JDK 25. Device tests and benchmarks were not run.
The ktlint baseline is keyed by line and column, so later edits to a baselined file can surface old findings again.
