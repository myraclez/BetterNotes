# M2-T18a PDF export filenames

- Added `PdfExportFilename` for the export dialog to suggest a name from the notebook title and local export date.
  Edited names get a single `.pdf` suffix, and blank edits use the suggestion.
- The filename keeps Unicode characters, replaces path separators and other invalid characters, guards against
  Windows device names, and fits within 255 UTF-8 bytes without cutting a code point or the date suffix.
- Six JUnit tests passed in a standalone Kotlin/JVM build with the repository's Kotlin and JUnit versions and
  JVM target 21. The Android Gradle build requires an SDK that was unavailable locally. No screens changed.
- M2-T18 will connect this code to the filename field and the dialog's export actions.
