# Status

The current state of the project. A new agent must be able to continue from this file and `docs/TASKS.md` alone.
What changed and when is in `docs/log/`: one file per change, so pull requests do not collide
(see "Handoff protocol" in `AGENTS.md`). Keep this file short: it describes now, not history.

## Current state

- **How work is planned:** since 2026-12-06 `docs/TASKS.md` is a list of features (decision 0020). The old
  numbered tasks are in `docs/archive/TASKS-M0-M2.md`. Checking on an emulator is enough to finish a feature;
  reference-tablet measurements are a separate list of hardware checks.
- **Built so far:** the notebook app (library, folders, cover changes, tabs, editor with pen, highlighter, eraser, lasso, text,
  pictures, shapes, pages, undo), PDF import with links and outline, search over titles, typed text and PDF text,
  and most building blocks of PDF export. Handwriting recognition is not chosen yet (decision 0015, HW-1).
- **Features in progress:** see the `claimed` rows in `docs/TASKS.md`.
- **Main branch builds:** yes. `./gradlew check`, `./gradlew :app:verifyRoborazziDebug` and
  `./gradlew assembleRelease` pass. `check` includes ktlint and Detekt (decision 0018). The unsigned arm64 release APK
  is about 11.7 MB (R8 on, PDFium included).
  Device timing and the native PDFium test run for the search work are still open.
- **What works (verified by tests):** notebook storage and page logs, crash-tail recovery, undo/redo model,
  eraser and lasso hit testing, selection kept on the page, thumbnail cache files, settings, PDF import with links
  and outline, search index with typed text and embedded PDF text, library search, notebook search, and the look
  of library, new notebook dialog, settings, offline open-source licenses, editor toolbar, and start animation
  (screenshots in `app/src/test/screenshots`).
- **PDF export:** page selection, layout, backgrounds, picture sizing, page assembly, links, bookmarks, ink
  geometry, ZIP, print adapter and page PNG exist in the `pdf` module. Putting them together (EXP-1) and the
  export dialog (EXP-2) are open.
- **On a device (phone, Samsung Galaxy A56, 1080 × 2340, font scale 1.3):** M1-T8 phone pass done on 2026-11-27.
  Cold start 530–800 ms (debug build). Pass: write, stroke eraser, undo/redo, lasso select, move, recolor,
  duplicate, page buttons, pages panel with ink thumbnails (live while writing), force-stop and reopen (all edits
  kept, reopens on the last page). No crash in logcat. Tile cache (M1-T10): janky frames while flipping and
  writing down from about 50 % to about 20 %, 90th percentile 48 ms to 22 ms (debug build, decision 0006).
  Not tested yet: stylus, pinch zoom and two-finger flip (adb cannot send multi-touch), any tablet.

## Next step

Anyone can pick an `open` feature in `docs/TASKS.md` (see `CONTRIBUTING.md` for how to claim one). Good first
picks that build on nothing open: EXP-1 (then EXP-2), ED-1, ED-12, PDF-4, DEV-2.

### Manual checks still open

Code for these is merged; nobody has tried every step by hand yet. **An emulator or any Android 10+ phone is
enough** unless the item says tablet. Remove an item here (and note it in your log file) when you have checked it.

1. **Emulator or phone:** M1-T11 (place a text box, type, move it with the round handle,
   Done, Delete, undo, force-stop and reopen) and M1-T12 (More → Insert picture, move, resize from the corner,
   Delete, undo, reopen, duplicate the notebook). M1-T13: with the pen draw a line, rectangle, triangle and circle
   and hold the pen still for half a second at the end (it should snap, with a tick); with the Shapes tool (More →
   Shapes on phones) draw the same and lift; check that handwriting is never changed and undo restores the stroke.
   M1-T14: New → Folder, open it, create a notebook inside, Move to folder from the notebook menu, back button and
   system back, rename and delete a folder (its notebooks go to the trash), restore one (it comes back at the top).
   M1-T15: open the app with existing notebooks after the update (all still there), create, rename and delete one,
   force-stop and reopen; look at the cold start time in logcat (`Displayed ... MainActivity`).
   M2-T5 to M2-T7, what is left after the phone pass of 2026-11-28: the password prompt (wrong password message,
   Cancel leaves no notebook, asks again after force-stop), a damaged or renamed non-PDF file (short message), in
   the import dialog leaving pages out by tapping and by typing a range and changing the cover, editor long-press
   Add page → Insert PDF pages (lands after the current page and jumps there), and Share → BetterNotes from another
   app (closed and open). Watch the first-page time in logcat for a 100-page PDF.
   Also check the app icon on the home screen. M0-T8: kill the app in the middle of a stroke
   (`adb shell am kill`), reopen, and check that only that stroke is lost.
2. **Emulator or phone, PDF text (M2-T10):** run `./gradlew :pdf:connectedDebugAndroidTest`. Import a PDF with
   text, restart the app during indexing, and search for a word unique to an imported page. Confirm the hit opens
   the right page.
3. **Emulator or phone, notebook search (M2-T12):** open a notebook with typed text and an imported PDF. Check
   next and previous, selection by page, and alignment of highlights during pan and zoom.
4. **Tablet only:** the measurements in "Hardware checks" in `docs/TASKS.md` (latency, allocations, stylus and
   multi-touch, editor smoothness while indexing and with search open, search speed).

HW-1 (choose the handwriting engine) needs handwritten pages from any stylus device: write short pages in German,
English and both, with everyday terms, umlauts and ß, keep them local, and compare the candidates from decision 0015
with the [page-query evaluator](../tools/handwriting/README.md#search-queries-on-notebook-pages).

## Known problems / open questions

- Open questions 1 and 3–8 in `docs/PLAN.md` still use their defaults. Question 7 is answered (free and open
  source, decision 0017); question 2 uses the default (0.8 s animation, cold starts only). See `docs/decisions/0002`.
- Inter is not bundled yet; the system sans-serif is used (DEV-1 needs the maintainer's OK to add the font file).
- Android Lint caches its analysis in the Gradle build cache and does not see edits to `local.properties`.
  If lint reports a stale `PropertyEscape` error, run `./gradlew :app:lintAnalyzeDebug --rerun --no-build-cache`.
- `local.properties` must escape the drive colon on Windows: `sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk`.
  Keep `local.properties` out of Git.
- **Handwriting and OCR:** the maintainer approved optional German and English handwriting model downloads
  requested in Settings. The no-telemetry rule still applies. Decision 0015 rules out ML Kit Digital Ink and
  identifies the next candidate evaluation. Scanned PDF OCR still needs its own engine decision.
