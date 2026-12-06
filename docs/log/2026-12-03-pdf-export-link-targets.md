# M2-T20a Internal page links in exported PDFs

- Added `PdfExportLinkTargets` to resolve a link on an imported PDF page to its destination in the export.
  The notebook and export can have different page order and indexes. A link to an omitted page has no export destination.
- The editor and exporter share the nearest-copy rule for repeated imports. Ties still use the earlier notebook page.
  The export mapper respects the source page’s import-time link setting.
- Seven mapping tests and four editor navigation tests passed in a standalone Kotlin/JVM build targeting JVM 17.
  The Android SDK was unavailable locally. No screens changed.
- M2-T20 will use the mapping when writing PDF link annotations. Web links, outlines and editable ink remain open.
