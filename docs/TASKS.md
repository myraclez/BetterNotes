# Tasks

One task at a time. Each task is about one hour of work and has acceptance criteria.
States: `todo`, `in progress`, `done`, `needs device` (code done, the device part of the criteria is not checked yet).
Only one task may be `in progress`. Split a task here before starting it if it looks bigger than about an hour.

## M0 · Ink engine spike

Gate: ink latency ≤ 20 ms on the reference tablet. **The gate is not measured yet** (no tablet connected).
The owner chose to keep building and measure later (docs/decisions/0002), so M1 work started before the gate.

| ID | Task | State | Acceptance criteria |
| --- | --- | --- | --- |
| M0-T1 | Agent handoff setup | done | `AGENTS.md` and pointer files exist; `docs/` has PLAN, STATUS, TASKS, decisions, design; git repo initialised with a first commit; remote added. |
| M0-T2 | Gradle project and modules | done | Kotlin + Compose project builds with `./gradlew assembleDebug`; modules from `AGENTS.md` §3 exist (empty is fine); dependency rules enforced (e.g. module graph check). |
| M0-T3 | CI pipeline | done | `.github/workflows/ci.yml` runs `check` (Android Lint, unit tests, module graph), Roborazzi verification and a release build on every push and pull request. |
| M0-T3b | ktlint and detekt | done | `check` runs Kotlin 2.4-compatible ktlint and Detekt. Existing findings are tracked in baselines so new findings fail the check (decision 0018). |
| M0-T4 | Design tokens | done | `design` module holds colors (derived from primary like the designs), sizes, radii, type and all icons; screenshot tests recorded in `app/src/test/screenshots`. |
| M0-T4b | Bundle the Inter font | todo | Inter (SIL Open Font License) in `design/src/main/res/font`, `BnType.family` uses it, screenshots re-recorded. Needs the owner's OK to add the font file. |
| M0-T5 | Low-latency canvas | needs device | `ink/InkCanvasView`: androidx.ink `InProgressStrokesView` (front-buffered GL) for the live stroke, motion prediction, unbuffered input. Still to do on a tablet: allocation trace shows no allocations per frame. |
| M0-T6a | Document pen-to-pixel measurement | done | Decision 0019 defines the setup, frame scoring, timing uncertainty, and the 20 ms gate for a reference-tablet run. |
| M0-T6 | Measure pen-to-pixel latency | needs device | Run the protocol from M0-T6a on the reference tablet. Record the setup, result and 20 ms gate outcome in `docs/STATUS.md`. |
| M0-T7 | Eraser | done | Stroke eraser and precise eraser on the canvas; hit testing unit-tested in `core-model` (`EraserTest`). |
| M0-T8 | Page log save and load | needs device | Strokes append to `pages/<id>.log` (protobuf, CRC32-framed) through one serial write lane; corrupt-tail recovery unit-tested. Still to do on a tablet: kill the app mid-stroke and check only that stroke is lost. |
| M0-T9 | Baseline benchmarks | todo | Macrobenchmark module measures cold start and stroke latency; baseline numbers stored; CI fails on > 10% regression. Needs a device. |
| M0-T11 | Open source release | done | Apache-2.0 `LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES.md` with the PDFium license texts in `third_party/licenses/`, `README.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, issue and pull request templates, `CODEOWNERS`, read-only CI token. `docs/STATUS.md` log split into `docs/log/` so pull requests do not collide. Decision 0017. The public repository starts from a fresh history with no personal data. |
| M0-T12 | Show open-source licenses in the app | done | Settings → About → "Open source licenses" lists the shipped components of `THIRD_PARTY_NOTICES.md` with their full license texts from `third_party/licenses/`, offline. Tablet and phone screenshots cover the list and the text. |

## M1 · MVP notebook app

Gate: start, open and flip targets pass in CI (needs M0-T9).

| ID | Task | State | Acceptance criteria |
| --- | --- | --- | --- |
| M1-T1 | Library screen | done | Sidebar (Documents, Favorites, Recent, Trash), cover grid, sort, notebook menu (open, rename, favorite, duplicate, trash), trash with restore, delete for good and empty trash (with confirmation). Screenshot `library.png`. |
| M1-T2 | New notebook dialog | done | Title, cover color, paper template, paper color, size; creates and opens the notebook. Screenshot `new-notebook.png`. |
| M1-T3 | Tabs | done | Open notebooks as tabs, close, survive process death (`rememberSaveable`), tabs of trashed notebooks close. |
| M1-T4 | Editor toolbar and pen options | done | Toolbar in design order; pen (fountain, ballpoint, brush), highlighter, eraser (whole stroke / precise), laser; width and color rows; choices saved in settings. Tools of later milestones are shown disabled. Screenshot `editor-toolbar.png`. |
| M1-T5 | Lasso and selection menu | done | Lasso selects strokes (80% inside), drag to move, menu: Copy, Duplicate, Color, Cut, Delete; paste from More; Ctrl+C/X/V/D, Delete. Convert to text (M2) and Ask ChatGPT (M4) come later. |
| M1-T6 | Undo and redo | done | Per page, 200 steps, written to the page log so they survive a crash; one eraser drag is one step; Ctrl+Z, Ctrl+Shift+Z, Ctrl+Y. |
| M1-T7 | Pages | done | Page counter with previous/next, two-finger swipe to flip, pages panel, add page (long-press: choose paper), delete page with confirmation, change paper template. |
| M1-T8 | Device verification pass | needs device | On a tablet: write, erase, lasso, zoom, flip, undo, kill and reopen; fix what breaks; record findings in `docs/STATUS.md`. **Phone pass done** (Galaxy A56, 2026-11-27): write, erase, undo, lasso move/color/duplicate, page buttons, pages panel, force-stop and reopen all pass; three bugs found and fixed. Still to do on a tablet: stylus, pinch zoom, two-finger flip (adb cannot send multi-touch). |
| M1-T9 | Page thumbnails with ink | done | Pages panel shows page content: rendered off the main thread, memory LRU plus disk cache in `thumbs/` keyed by the page log stamp (decision 0005). Library covers stay as designed. Verified on the phone: live update while writing, update after leaving a page. |
| M1-T10 | Tile cache | done | `PageLayerView` composites 256 px tiles rendered on two background threads (decision 0006); zoom keeps the old level until the new one is ready; new strokes stay visible through an overlay. Phone (debug): janky frames 50 % → about 20 %, 90th percentile 48 ms → 22 ms. Allocation trace on a tablet still to do. |
| M1-T11 | Text tool | needs device | Tap with Text to place a text box; edit, move, delete; stored as a new page-log record type (decision 0007, additive, old logs tested byte for byte). Code, unit tests and screenshots done; still to check on the phone: placing, typing with the keyboard, moving, deleting, undo, reopen. |
| M1-T12 | Image tool | needs device | Insert an image from the photo picker; move, resize, delete; original file copied into the package unchanged (decision 0008: `assets/<sha-256>.<ext>`, ImageDecoder with EXIF rotation, 32 MB decode cache). Code and unit tests done; on the phone still to check: picker, placing, move, corner resize, Delete, undo, reopen, duplicate notebook. Tablet toolbar has the button; phones use More → Insert picture. |
| M1-T13 | Shapes | needs device | Shape tool and "hold to straighten" for pen strokes. Recognized lines, triangles, quadrilaterals and ellipses are stored as ordinary ink strokes (decision 0009, no format change). Code and unit tests done; on the phone still to check: hold to snap, Shapes tool (More → Shapes), handwriting left alone, undo. Editable shape objects with fill come later. |
| M1-T14 | Folders | needs device | Create folders in the library, move notebooks into them. Nested folders in `folders.pb`, `folderId` in each notebook (decision 0010, additive). Code, unit tests and screenshots done; on the phone still to check: create, open, back, move, rename, delete, restore. |
| M1-T15 | Library index database | needs device | Room index `library-index.db` (decision 0011), rebuildable from the packages: the library shows from one query, then a stamp check repairs changed, new and missing packages. Code and unit tests done (2,000 notebooks round trip). On a device still to check: existing notebooks after the update, create, rename, delete, reopen, cold start time. |
| M1-T16 | Phone layout | done | Compact layouts below 600 dp (decision 0004): library section menu and smaller covers, one-column new notebook dialog, short editor toolbar, settings list then page, scaled start animation. Phone screenshots `phone-*.png`. Smoke-tested on a Galaxy A56: start, create notebook, write with the finger, undo enabled, no crash. |

## M2 · PDF, search and export

Gate: search under 150 ms across 1,000 notebooks (M2-T15, on the reference tablet).
Scope from `docs/PLAN.md` ("PDF import and export", Search in "Editor toolbar", Roadmap). Designs:
`docs/design/artboards/ImportPDF.dc.html` and `ExportPDF.dc.html`. There is no search artboard; search screens use
the existing tokens and components and follow the Editor and Library artboards.
Order: A (PDF) first, because search and export both need PDF pages. Tasks marked **owner** need an answer first.

**A. PDF pages**

| ID | Task | State | Acceptance criteria |
| --- | --- | --- | --- |
| M2-T1 | PDF engine decision | done | **Bundled PDFium, arm64 only (decision 0012), approved by the owner.** Decision 0012 compares the framework `PdfRenderer` (PDFium inside, no APK cost, text only on new Android versions, cannot copy pages into a new PDF) with a bundled PDFium build plus a small JNI layer. Criteria: render regions, text with positions, links and outline, password, copying original pages into an export, APK size (stay under 25 MB), load on first use. The engine lives only in `pdf`. **Owner** if the choice adds more than about 5 MB to the APK. |
| M2-T2 | PDF pages in the file format | done | Decision 0013: `PageMeta` gains an optional PDF background (asset name of the unchanged PDF, page index, page box), additive like decision 0010, with golden-byte tests for old metas. The PDF is stored once in `assets/` by SHA-256 (reuses `NotebookStore.importAsset`). |
| M2-T3 | PDF engine in the `pdf` module | done | Open a PDF (optional password, never stored), page count and sizes, render a page region into a bitmap at a given scale, close. Runs only off the main thread; the engine loads on first use, never at start-up. Unit tests with small fixture PDFs in `pdf/src/test/resources` (normal, rotated page, password, damaged file). |
| M2-T4 | Draw PDF pages | done | The tile cache (decision 0006) and page thumbnails (decision 0005) draw the PDF page under ink, text and pictures. A 500-page PDF opens like a 5-page one (only visible tiles render). Ink on PDF pages works with every tool. Screenshot test of a PDF page with ink. |
| M2-T5 | Import a PDF as a new notebook | needs device | Library New → Import PDF (system picker). The PDF is copied unchanged into `assets/`, one page per PDF page in its own size, title from the file name, cover from the first page. The notebook opens when the first page is drawn; page count and sizes are read in the background. Damaged and password PDFs show a short message or the password prompt. |
| M2-T6 | Import dialog | needs device | Dialog as in `ImportPDF.dc.html`: Import as (new notebook or add to a notebook with position), pages (All or a range like 1–3, 7, tap thumbnails to leave pages out), title, cover. Editor long-press Add page → Insert PDF pages opens it in "add" mode. Screenshot `import-pdf.png` (and a phone variant). Done without the three switches of the artboard: "Keep links and outline" comes with M2-T8, "Recognize text in scans" with M2-T10/M2-T14, "Include in backups" with M3. |
| M2-T7 | Open with and Share to BetterNotes | needs device | Manifest intent filters for `application/pdf` (VIEW and SEND); the import dialog opens with the file. Works with the app closed and open. |
| M2-T8 | PDF links and outline | done | Links on PDF pages are tappable (page links jump, web links ask first and open outside the app); the PDF outline is shown in the pages panel as a list. Off when "Keep PDF links and outline" is off at import. |

M2-T6 parser coverage includes pasted page ranges separated by tabs and line breaks. The device checks in
`docs/STATUS.md` still apply.

**B. Search**

| ID | Task | State | Acceptance criteria |
| --- | --- | --- | --- |
| M2-T9 | Search index | done | Decision 0014: full-text table in `library-index.db` (FTS4 from the framework SQLite, or FTS5 with the bundled SQLite driver; measure APK cost). One row per page and source (title, typed text, PDF text, handwriting), rebuildable from the packages like decision 0011. Typed text and titles are indexed in the write lane after a page changes (debounced). Unit tests: insert, update, delete, rebuild, German umlauts and prefixes ("Mathe" finds "Mathematik"). |
| M2-T10 | PDF text in the search index | needs device | Decision 0016. WorkManager extracts embedded text after import and yields during editor input. Hits use notebook page IDs and rebuild from package caches. Unit tests pass and the instrumentation APK builds. Still to run the native device fixtures and check editor latency on the tablet. |
| M2-T10a | Verify PDF indexing resumes after restart | done | Interrupt indexing after one imported page, then reopen the same notebook package and Room database. A host test verifies that indexing reads only the unfinished source page and both search hits resolve to the original notebook pages. |
| M2-T11 | Library search | done | Search field in the library header (Ctrl+F there): results grouped by notebook with page number and a marked snippet while typing; tapping opens the notebook at that page. Trash is excluded. Tablet and phone screenshots. Device timing is tracked in M2-T15. |
| M2-T12 | Search in a notebook | needs device | Toolbar Search, More → Search notebook on phones, or Ctrl+F. Matching pages in order with next and previous. Typed and embedded PDF matches are highlighted on the open page. Tablet and phone screenshots pass and the instrumentation APK builds. Run the rotated-PDF fixture and check pan, zoom and latency on the tablet. |
| M2-T13 | Handwriting recognition decision | done | Decision 0015 records the owner-approved German and English opt-in downloads, the ML Kit SDK size evidence and its telemetry conflict, and the evaluation of a telemetry-free alternative. |
| M2-T13a | Evaluate PP-OCRv6 handwriting recognition | done | Compare Tiny and Small locally in German and English. Record the model sizes, character errors and search terms recovered, including stroke lines replayed from BetterNotes logs. Neither candidate recovered enough terms on real handwriting. See decision 0015. |
| M2-T13c | Evaluate handwriting-specific recognition | done | Compare DE·HTR v2 and Inria's handwriting recognizer with the Paddle baselines. Measure 24 genuine English stylus lines after BetterNotes log replay. Decision 0015 records the results and why no candidate advanced. |
| M2-T13d | Validate search recall on real notebook pages | todo | Evaluate the best German and English desktop candidates on consented or purpose-written BetterNotes pages from the reference tablet. Check recognition of handwritten search terms and false hits where those terms are absent, including mixed-language notes. Use the results to choose whether to advance an engine or evaluate another candidate. |
| M2-T13e | Score handwriting search hits by notebook page | done | The desktop evaluator accepts page IDs and explicit expected hits and misses. It combines predictions across each page's lines and reports recall and false hits by corpus. Python tests cover mixed-language queries, empty recognition and invalid input. Tablet capture and model comparison are part of M2-T13d. |
| M2-T13b | Verify the recognizer on Android | todo | Package the chosen candidate with a telemetry-free runtime and show any needed model download and size in Settings. Verify offline inference, an arm64 release APK under 25 MB, and the editor latency budgets on the reference tablet. |
| M2-T14 | Recognize handwriting for search | todo | Use the recognizer from M2-T13b. Pages are recognized in the background some seconds after writing stops, never on the main thread and never while the pen is down. Cache results in the package by page stamp and index them. Test scheduling and caching. Check writing latency on the tablet. |
| M2-T15a | Host search timing test | done | Build a file-backed index for 1,000 synthetic notebooks with varied page text. Measure the first result batch through the library search repository and verify its order and snippets. |
| M2-T15 | Search speed gate | todo | Use the workload from M2-T15a in an Android benchmark. Measure first results ≤ 150 ms on the reference tablet and record the result in `docs/STATUS.md`. |
| M2-T16 | Convert to text | todo | Lasso menu Convert to text: recognized text of the selected strokes becomes a text box at the same place (strokes removed, one undo step). Uses the recognizer from M2-T14. |

**C. Export and share**

| ID | Task | State | Acceptance criteria |
| --- | --- | --- | --- |
| M2-T17 | PDF export engine | todo | Notebook (or a page range) to a PDF in the background: ink as vectors, text boxes as text, pictures at 150 dpi (High: full size), paper backgrounds on or off, paper size as in the notebook or fit to A4/Letter. PDF-origin pages reuse the original page if the engine allows it (M2-T1), otherwise render at 300 dpi. No effect on the editor (runs on its own dispatcher). Unit tests on the generated file (page count, sizes, text present). |
| M2-T17a | Assemble and save PDF export pages | done | PDFium writes ordered blank and copied pages into a new PDF at their original sizes. Copied pages keep rotation and selectable text. Host failure tests and the Android assembly fixture pass. |
| M2-T17c | Plan PDF export page layout | done | Select pages in notebook order, preserve original sizes or fit to A4 or Letter with consistent scaling and centering. JVM tests cover mixed sizes, both orientations and invalid input. |
| M2-T17d | Size embedded pictures for PDF export | done | Normal caps embedded pictures at 150 DPI at their final page size without upscaling. High keeps source pixels. The notebook PDF writer uses this policy in M2-T17. |
| M2-T17e | Prepare vector paper backgrounds for PDF export | done | Emit native paper colors and vector marks that match the notebook’s ruled, grid and dotted templates. With backgrounds disabled, emit only white. Cover the geometry and imported PDF behavior with JVM tests. |
| M2-T18a | Prepare filenames for PDF export | done | Suggest the notebook title and export date, normalize edited names to portable PDF filenames, and cover both with JVM tests. |
| M2-T18 | Export dialog | todo | Dialog as in `ExportPDF.dc.html`: pages, backgrounds, quality, paper size, editable file name from M2-T18a, live preview of the first page, Then: Share (share sheet via a FileProvider), Save to folder (system picker) or Print. Opened from toolbar Export, the notebook menu and the page menu. Screenshot `export-pdf.png` (and a phone variant). |
| M2-T18b | Resolve export page selections | done | All, Current, Range and Selected resolve to notebook-ordered page indexes. Range uses the same syntax as PDF import. Unit tests cover invalid ranges and empty or stale selections. |
| M2-T19a | Package notebook PDFs into one ZIP | done | Stream completed notebook PDFs into an atomic ZIP on a background dispatcher. Keep order, give duplicate names distinct archive entries, and test cleanup and cancellation. |
| M2-T19b | Android print document adapter | done | Accept printer attributes and page selection from `PrintManager`, run the shared PDF writer off the main thread, and report success, cancellation or failure. Host tests cover layout, range mapping and spool file ownership. |
| M2-T19 | Print, page image, several notebooks | todo | Print through `PrintManager` with the same pipeline; export one page as PNG; library select mode exports several notebooks using the ZIP writer from M2-T19a. |
| M2-T19c | Render a notebook page as PNG | done | Render the open page off the main thread at up to 2,048 pixels on the longest edge, and publish the PNG only after encoding succeeds. Unit tests cover sizing and failures and the Android fixture verifies rendering and cleanup. Page-menu save and share remain part of M2-T19. |
| M2-T20 | Links, outline and editable annotations in export | todo | Export options "Links and outline" and "Annotations: Editable" (ink as standard PDF ink annotations other apps can change). Depends on the engine from M2-T1. |
| M2-T20a | Remap internal page links for PDF export | done | Map links on imported PDF pages to their output page indexes. Preserve the editor’s nearest-copy behavior and skip targets omitted from the export. Cover mixed PDFs and repeated imports on the JVM. |
| M2-T20b | Preserve bookmarks in partial PDF exports | done | Remap bookmark destinations to output page indices, drop branches with no retained destinations, and keep ancestor headings for retained descendants. PDF writer integration remains in M2-T20. |
| M2-T20d | Position link annotations on exported sheets | done | Clip imported links to the source page and apply the export layout. Produce rectangles in PDF coordinates with output page destinations or supported web and mail addresses. Cover original size, A4, Letter, page selection and disabled links in JVM tests. |
| M2-T20c | Prepare editable ink geometry for PDF export | done | Map saved stroke paths, widths, colors and opacity to the output sheet. JVM tests cover placement, taps and invalid geometry. Writing PDF Ink annotations remains part of M2-T20. |

**Later in M2, after the gate:** OCR for scanned PDF pages (option "Recognize text in scanned pages" at import,
evaluate a local OCR engine under the telemetry rule in decision 0015), drag a PDF onto the library or a page, Tape
Revealed/Covered in export (after the tape tool exists).

## Later phases

M3 Backups · M4 Browser and ChatGPT · M5 1.0. See `docs/PLAN.md` → Roadmap.
Split each into tasks here before starting it. The `.bnote` single-file export is planned with M3 (same zip format
as backups).
