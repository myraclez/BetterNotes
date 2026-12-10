# Tasks: the feature list

This is the list of features BetterNotes still needs. Pick one that is `open`, claim it, plan it yourself and
build it. How that works is in `AGENTS.md` section 8 and in `CONTRIBUTING.md`. Decision 0020 explains why the list
holds features and not small steps.

- **States:** `open` (anyone may take it), `claimed #12` (someone works on it, see the issue), `done`.
- **One feature per claim.** You plan the steps yourself, in the issue or the pull request, not here. A feature may
  land in several pull requests; each one keeps `main` green and says which feature it belongs to.
- **Done when** is what the user can do at the end. Tests, screenshots and the rest of `AGENTS.md` section 7 apply
  to every feature and are not repeated here.
- **Too big?** Split it into two features here (new IDs, same area) in your first pull request.
- **Missing a feature?** Add a row with state `open` in a pull request, or open an issue. Keep to `docs/PLAN.md`
  and the "not in scope" list in `AGENTS.md`.
- **Builds on** names features that must be `done` first.
- Checks that need real hardware are in [Hardware checks](#hardware-checks) at the end. They never block a feature.

Old task IDs such as `M2-T14` are kept in [docs/archive/TASKS-M0-M2.md](archive/TASKS-M0-M2.md).

## Export and share

Design: `docs/design/artboards/ExportPDF.dc.html`. Plan: `docs/PLAN.md` → "PDF import and export".
Most building blocks are already in the `pdf` module (old tasks M2-T17a to M2-T20d): page selection, layout, paper
backgrounds, picture sizing, file names, page assembly, link and bookmark remapping, ink geometry, ZIP writer,
print adapter and page PNG.

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| EXP-1 | Write a notebook as PDF | open | A notebook or a page selection becomes one PDF in the background: ink as vectors, text boxes as text, pictures at 150 dpi (High: full size), paper backgrounds on or off, size as in the notebook or fit to A4/Letter, imported PDF pages reused unchanged. The editor stays smooth while it runs. (Old M2-T17.) | — |
| EXP-2 | Export dialog | open | Toolbar Export, the notebook menu and the page menu open the dialog from the artboard: pages, backgrounds, quality, paper size, file name, live preview of the first page; then Share, Save to folder or Print. Tablet and phone layouts. (Old M2-T18.) | EXP-1 |
| EXP-3 | Print, page image, several notebooks | open | Print through the system print dialog; the page menu saves or shares the page as PNG; library select mode exports several notebooks as one ZIP. (Old M2-T19.) | EXP-1 |
| EXP-4 | Links, outline and editable ink in export | open | Export options "Links and outline" and "Annotations: Editable" work: links and bookmarks survive, and ink can be changed in other PDF apps. (Old M2-T20.) | EXP-1 |
| EXP-5 | Single-file notebook export (`.bnote`) | open | Export a notebook as one `.bnote` file and open it again in BetterNotes as a copy. Same ZIP format as backups; needs a decision file for the format. | BAK-1 |

## PDF and import

Design: `docs/design/artboards/ImportPDF.dc.html`. Plan: `docs/PLAN.md` → "PDF import and export".

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| PDF-1 | Drag a PDF onto the library or a page | open | Dropping a PDF from another app (split screen) opens the import dialog: as a new notebook on the library, as new pages on a page. | — |
| PDF-2 | Import pictures as a notebook | open | Library "+ New" → Import image: one or more pictures become a notebook, one page per picture. | — |
| PDF-3 | Recognize text in scanned PDF pages | open | Import option "Recognize text in scanned pages": scanned pages become searchable, on the device, in the background. Needs an engine decision under the telemetry rule (decision 0015). | — |
| PDF-4 | Outline and bookmarks panel | open | The disabled Outline button works: the PDF outline plus pages the user bookmarked from the page menu; tap to jump. | — |

## Search and handwriting

Plan: decision 0015 and `tools/handwriting/README.md`.

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| HW-1 | Choose the handwriting engine | open | The best German and English candidates are compared on real or purpose-written BetterNotes pages (any stylus device is fine), with the page-query evaluator, and decision 0015 names the engine to ship or the next candidate. (Old M2-T13d.) | — |
| HW-2 | Handwriting search | open | Handwritten words are found by library and notebook search. The model is an opt-in download in Settings with its size shown; recognition runs offline in the background after writing stops, never while the pen is down; results are cached per page. (Old M2-T13b and M2-T14.) | HW-1 |
| HW-3 | Convert to text | open | Lasso menu → Convert to text turns the selected strokes into a text box at the same place, one undo step. (Old M2-T16.) | HW-2 |
| HW-4 | Search speed benchmark | open | An Android benchmark runs the 1,000-notebook workload from `LibrarySearchTimingTest` and reports time to first results (target 150 ms on the reference tablet). Writing it needs only an emulator; the tablet number goes in [Hardware checks](#hardware-checks). (Old M2-T15.) | DEV-2 |

## Editor tools

Plan: `docs/PLAN.md` → "Editor toolbar" and "Object context menus". Design: `docs/design/artboards/`.
Tools that are disabled in the toolbar today are listed here. Some rows (ED-9, ED-10, ED-13, ED-14) may be partly
built already: check the code first and plan only what is missing.

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| ED-1 | Read-only lock | open | A toolbar toggle turns off all tools for scrolling and presenting; pan, zoom and flip still work. | — |
| ED-2 | Ruler and protractor | open | Two-finger ruler on the page; strokes along it come out straight; live angle. | — |
| ED-3 | Tape | open | Tape strips cover ink; tap to reveal or hide; pill menu Reveal, Reveal all on page, Hide all on page, Color, Delete. New page-log record (decision file). | — |
| ED-4 | Sticky notes | open | Colored note with ink or text, collapsible; pill menu Color, Collapse, Copy, Duplicate, Delete. | — |
| ED-5 | Stickers | open | Local sticker packs; any selection can be saved as a sticker and placed again. | — |
| ED-6 | Audio recording | open | Record while writing; strokes get timestamps; tap ink to play from that moment; clips can be renamed, deleted and exported as M4A. | — |
| ED-7 | Scan document | open | Camera scan with edge detection adds pages to a notebook or makes a new one. | — |
| ED-8 | Editable shapes | open | Shapes stay shapes (line, arrow, rectangle, ellipse, triangle, star) with fill, line color and line style; pill menu as in the plan; Convert to ink. | — |
| ED-9 | Picture editing | open | Crop, rotate 90°, flip, round corners and border for pictures, from the picture pill menu. | — |
| ED-10 | Text box styles | open | Font, size, bold, lists and color for text boxes. | — |
| ED-11 | Object context menus | open | Every object type has the pill from the plan, and Delete shows a 5-second Undo bar instead of asking. Items whose feature is missing are left out. | — |
| ED-12 | Page menu and page reorder | open | Drag to reorder in the pages panel; page menu with Add before/after, Duplicate, Change template, Bookmark, Rotate, Copy or move to notebook, Clear page. | — |
| ED-13 | Customizable toolbar | open | Long-press a tool to add, remove or move it; toolbar top, bottom or left; up to six presets per pen; stylus side button swaps two favorite tools. | — |
| ED-14 | Lasso modes | open | Rectangle lasso, and "ink only" or "everything" selection. | — |
| ED-15 | Tab menu | open | Tab menu: Close, Close other tabs, Pin tab. | — |

## Library

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| LIB-1 | Templates section | open | The library has Templates from the design: save a notebook as a template, start a notebook from one. | — |
| LIB-2 | Change cover | done | Notebook menu → Change cover with the covers from New notebook. | — |
| LIB-3 | First-run screen | open | A short first-run screen (design it first in `docs/design/`, see the artboard list). | — |

## Backups

Plan: `docs/PLAN.md` → "Backups". Backups never sync back and never restore without the user asking.

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| BAK-1 | Backup to a local folder | open | Back up now writes a versioned snapshot of the library to a folder the user picked (also SD cards): only changed, content-hashed chunks are written, the snapshot file is written last, old versions are pruned. Format in a decision file. No visible effect on the editor. | — |
| BAK-2 | Restore | open | Browse snapshots by date; restore one, some or all notebooks as copies, or Replace. A clean device restores from a folder. Restore flow designed in `docs/design/` first. | BAK-1 |
| BAK-3 | Encrypted backups | open | Optional passphrase: AES-256-GCM, key via Argon2id, passphrase never stored in the backup target. | BAK-1 |
| BAK-4 | Backup schedule | open | Manual, on close, hourly, daily, weekly; Wi-Fi only, charging, skip on low battery; pauses while the pen is on the screen. | BAK-1 |
| BAK-5 | Backup status in the library | open | The sidebar shows the last backup time; an accent dot marks notebooks not yet backed up; "Include in backups" per notebook. | BAK-1 |
| BAK-6 | Google Drive target | open | Backups go to a visible "BetterNotes Backups" folder with the narrow "files this app created" scope; the token stays in Android encrypted storage. | BAK-1 |
| BAK-7 | More targets | open | USB drive, OneDrive, Dropbox, WebDAV/Nextcloud. Split into one feature per target when you start. | BAK-1 |

## Browser and ChatGPT

Plan: `docs/PLAN.md` → "ChatGPT panel and integrated browser". Both load only on first use and add nothing to cold
start.

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| WEB-1 | Browser panel | open | Ctrl+B or the toolbar opens a System WebView in its own process beside the page (split, floating or tab); DuckDuckGo default, tracker and ad blocking on. | — |
| WEB-2 | Clip from the browser | open | Selected text or pictures go onto the page (button or drag) with a source link; reader mode. | WEB-1 |
| GPT-1 | ChatGPT panel | open | Ctrl+Alt+Right Shift opens the panel; the user connects their own account or API key (open question 1 in the plan); nothing is sent before Send; history stays on the device. | — |
| GPT-2 | Ask ChatGPT about notes | open | "Can read" Selection, This page or Notebook; handwriting is sent as recognized text; quick chips Summarize, Fix spelling, Translate, Make flashcards, Explain. | GPT-1, HW-2 |
| GPT-3 | Tracked edits from ChatGPT | open | Replies that change text come back as tracked suggestions with Accept all or one by one. | GPT-2 |

## Settings, polish and project

| ID | Feature | State | Done when | Builds on |
| --- | --- | --- | --- | --- |
| SET-1 | Settings · Storage & Privacy | open | Design the screen in `docs/design/`, then build it: storage used, clear caches, browsing data. | — |
| SET-2 | Shortcut recording | open | Settings · Keyboard & Gestures: tap a shortcut to record a new one; conflicts are shown at once. | — |
| SET-3 | App icon and theme choices | open | The Appearance options from the design that are still missing (check the artboard against the screen). | — |
| APP-1 | Accessibility pass | open | TalkBack labels, touch targets and font scaling checked on every screen; problems fixed. | — |
| DEV-1 | Bundle the Inter font | open | Inter (SIL OFL) in the `design` module and used everywhere; screenshots re-recorded. Needs the maintainer's OK first. (Old M0-T4b.) | — |
| DEV-2 | Benchmark module | open | A Macrobenchmark module measures cold start, notebook open and page flip. It builds and smoke-runs on an emulator (numbers there are not meaningful); real numbers come from hardware and are stored as baselines. (Old M0-T9.) | — |

## Hardware checks

Things that only real hardware can answer. They never block a feature or a pull request: anyone with the device
can do one and report the result in a `docs/log/` file. Functional checks of a feature are done on an emulator or
any device as part of that feature (see `AGENTS.md` section 7).

**On the reference tablet (Galaxy Tab S9 FE class) or another stylus tablet:**

| Check | What to do |
| --- | --- |
| Pen-to-pixel latency | Run the protocol in decision 0019; target ≤ 20 ms. (Old M0-T6.) |
| No allocations while drawing | Allocation trace while writing and panning shows nothing per frame. (Old M0-T5, M1-T10.) |
| Stylus, pinch zoom, two-finger flip | Write with the stylus, pinch zoom, flip with two fingers. (Rest of old M1-T8.) |
| Editor stays smooth during background work | Write and flip while an imported PDF is being indexed. (Old M2-T10.) |
| Notebook search on the tablet | Pan and zoom with search highlights open; latency with search open and closed. (Old M2-T12.) |
| Search speed | Run HW-4 and record the time to first results against 150 ms. |
| Speed targets | Run the benchmarks from DEV-2 and record the numbers in `docs/STATUS.md`. |

**On an emulator or any phone (open from the old device checks, see `docs/STATUS.md` for the steps):** text box,
pictures, shapes, folders, library index after an update, PDF import (password, damaged file, page picker, insert
pages, Share to BetterNotes), and `./gradlew :pdf:connectedDebugAndroidTest`. When you check one, note it in your
log file and remove it from the list in `docs/STATUS.md`.
