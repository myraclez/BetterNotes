# Single-page PNG rendering (M2-T19c)

`EditorController.exportCurrentPagePng` finishes pending edits and takes a snapshot of the loaded page on the
main thread. A background lane reuses the whole-page renderer for paper, PDF backgrounds, pictures, ink and
typed text. The longer bitmap edge is capped at 2,048 pixels. Invalid page sizes are rejected before allocation,
and an unavailable PDF background fails the export before any output is published.

The encoder writes to a temporary file beside the requested destination and replaces the destination only after
successful encoding. Failure or cancellation before publication removes the temporary file. The save/share
action remains under M2-T19.

Four JVM cases passed for sizing, encoding failure, retry and cancellation. `PagePngExportTest` covers paper and
PDF backgrounds and failure while publishing. Its runtime check needs an Android device because the Ink renderer
uses native libraries.

On the Android 15 (API 35) x86_64 tablet emulator, all three PNG instrumentation tests passed. They
cover output dimensions, a PDF background supplied by a test double, and failed-publication cleanup.
