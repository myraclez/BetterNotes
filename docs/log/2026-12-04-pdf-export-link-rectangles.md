# M2-T20d Position links on exported sheets

`PdfExportLinkTargets.linksOnSheet` takes the source page's links and the layout from M2-T17c. It clips each
rectangle to the visible source page, applies the same scale and margins as the content, and returns PDF points
measured from the bottom left of the output sheet. Source rotation is already reflected in PDFium's display
coordinates. Overlapping links retain their source order.

Internal links use the output page index from M2-T20a. Web and mail links share the editor's address handling.
The mapper skips omitted destinations, unusable rectangles and pages with links disabled. The PDF writer still
needs to emit these annotations as part of M2-T20.

JVM tests exercise original-size, A4 landscape and Letter portrait pages, clipping, page selection, unsupported
addresses and both link settings. This change runs in export preparation and leaves the pen drawing path untouched.

The debug and release builds, `check` and `:app:verifyRoborazziDebug` passed on Windows. The six link geometry
and address tests passed. The optional handwriting evaluation fixture was skipped. Device benchmarks were not run.
