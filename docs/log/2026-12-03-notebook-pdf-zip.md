# M2-T19a Package notebook PDFs into one ZIP

- Added `PdfExportArchive` to stream completed PDFs into a single ZIP on an injected dispatcher. Entries
  retain selection order. Duplicate names get numbered suffixes, and names containing paths are rejected.
- The writer syncs a unique temporary file in the destination directory before moving it into place.
  Cancellation is checked between reads and before publication. A failed write removes the temporary file
  and preserves any existing destination.
- Eight JUnit tests passed in a standalone build using the repository’s Kotlin, coroutines and JUnit versions
  and JVM target 21. The Android SDK was unavailable locally. No screens changed.
- M2-T19 still needs to connect library selection to PDF generation and ZIP sharing, add Print, and export a page as PNG.
