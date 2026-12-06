# Android print document adapter

M2-T19b adds a `PrintDocumentAdapter` in `pdf`. It reports the selected document's page count, sends Android's
printer attributes and page ranges to the shared PDF writer on the supplied background dispatcher, and closes the
spool file before reporting the result. Cancelling a write cancels PDF generation and allows the spooler to request
another write.

All eight focused tests passed with `./gradlew :pdf:testDebugUnitTest --tests '*NotebookPrintAdapterTest'`. They cover
layout changes, ordered ranges, all pages, invalid ranges, cancellation before and during export, and spool file
closure on success, cancellation and failure.

M2-T19 still needs the PDF export dialog and engine. When wiring the dialog's Print action, pass the adapter to
`PrintManager.print`, map the requested ranges into the selected notebook pages, and check cancellation between
pages in the writer. Verify printer media changes, Save as PDF and a real printer on Android.

On the Android 15 (API 35) x86_64 tablet emulator, the print adapter wrote the selected pages through an
Android file descriptor. The test reopened the spool file with Android PdfRenderer and checked page order and size.
