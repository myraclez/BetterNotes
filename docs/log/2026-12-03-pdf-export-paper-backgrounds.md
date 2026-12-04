# M2-T17e Vector paper backgrounds for PDF export

- Added vector paper fills, ruled lines, grid lines and dots for the export writer using the editor’s paper colors and spacing.
- With backgrounds disabled, the emitter draws plain white for native and imported pages. When enabled on an imported page,
  the writer supplies the original PDF background separately.
- Seven standalone Kotlin/JVM tests passed at JVM target 17. The shared rule-width constant produced identical JVM instructions
  for the editor paper painter. The Android SDK and reference-tablet timing were unavailable locally.
- M2-T17 will connect the vector marks to PDFium and clip them to the placed page before drawing the notebook content.
