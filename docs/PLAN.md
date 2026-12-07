# BetterNotes — Build plan

Exported from the live plan document on 2026-11-27. This file is the copy agents work from.
When the plan changes, update this file in the same commit as the code that follows it.

BetterNotes is a native Android tablet app for handwritten notes. Everything lives on the device. The cloud only holds backups. Speed is the first priority and every feature has to fit inside the speed budget.

## Goals and non-goals

**Goals**

- **Local-first.** No account, no sign-in, no server. The app works fully in airplane mode.
- **Backups, not sync.** Backups go to local folders, USB and cloud services. They are snapshots you restore on purpose. Nothing syncs both ways in the background.
- **Fast.** Ink appears under the pen with no visible lag. Opening, flipping and searching feel instant. No spinners for normal actions.
- **Goodnotes-level editor.** Pen, highlighter, eraser, lasso, text, shapes, images, stickers, PDF annotation, page templates and tabs.
- **Two optional helpers.** An integrated browser (Ctrl+B) and a ChatGPT panel (Ctrl+Alt+Right Shift) that uses the user's own ChatGPT account. No built-in AI.
- **The look in the designs.** Black and dark green, small controls, accent color used rarely. Primary and accent can be changed.

**Non-goals for 1.0**

- Real-time collaboration or shared notebooks.
- A separate phone design. Phones get a compact version of the tablet layout (decision 0004).
- iOS, Windows or web versions.
- Our own AI model, our own servers or analytics.

## Speed budget

Measured on a mid-range reference tablet (Galaxy Tab S9 FE class). A change that misses a target does not ship until it is fixed.

| Action | Target | How we hit it |
| --- | --- | --- |
| Pen tip to visible ink | ≤ 20 ms, felt as zero | Front-buffered GPU rendering plus motion prediction |
| Pan and zoom | Refresh rate (120 fps on 120 Hz), never below 60 | Tiled page cache, GPU compositing, no work on the UI thread |
| Page flip | No dropped frame | Next and previous pages rendered ahead |
| Cold start to usable library | ≤ 600 ms with the start animation off | Lazy modules, baseline profile, covers from a disk cache |
| Open a 100-page notebook | First page drawn in ≤ 250 ms | Only the visible page is loaded; the rest stream in |
| Search 1,000 notebooks | First results in ≤ 150 ms | SQLite FTS5 index of typed text, PDF text and recognized handwriting |
| Library with 2,000 notebooks | Scrolls at refresh rate | Pre-made cover thumbnails, paged grid |
| Saving | Each stroke on disk within 1 s, no Save button | Append-only page log written off the UI thread |
| Backup running | No visible effect on the editor | Low-priority background work that pauses while writing |

**Rules that keep it fast**

- Nothing heavy on the main thread.
- Macrobenchmarks for start, open, flip and scroll run on every merge and fail the build on a regression over 10%.
- Ship a baseline profile.
- APK under 25 MB; browser, ChatGPT and PDF engine load on first use.
- Animations never block input. The start animation plays while loading happens and never adds waiting time beyond its one minimum pass.

## Architecture and tech stack

Native Kotlin. Jetpack Compose draws menus and screens. The page canvas is a separate GPU surface that Compose never redraws.

| Layer | Choice | Why |
| --- | --- | --- |
| Language | Kotlin, coroutines | Native speed |
| UI chrome | Jetpack Compose with our own theme | Matches the designs; colors from Primary and Accent |
| Ink canvas | SurfaceView with front-buffered OpenGL (androidx.graphics low-latency) | Live stroke drawn straight to the screen |
| Strokes | androidx.ink | Tested pressure, tilt, smoothing, eraser hit tests |
| Motion prediction | androidx.input | Draws a few ms ahead of the pen |
| PDF | PDFium (native) | Fast rendering, text extraction, annotation export |
| Handwriting recognition | On-device engine to be evaluated under decision 0015 | Search and ink-to-text in German and English. Model downloads require a request in Settings. |
| Database | SQLite via Room, FTS5 | One small index for library and search |
| Background work | WorkManager | Backups with Wi-Fi, charging, battery conditions |
| Browser | Android System WebView in its own process | Small APK; a WebView crash cannot take down the editor |
| Dependency injection | Hilt, or manual wiring if start time suffers | Measured against the cold-start target |

**Modules:** `core-model`, `core-storage`, `ink`, `editor`, `library`, `pdf`, `backup`, `browser`, `chatgpt`, `settings`, `design`. Allowed dependencies are listed in `AGENTS.md`.

The editor writes strokes to page logs while the canvas reads pre-drawn tiles, so neither waits on the other. Only the browser, ChatGPT and backups reach the network, and only when the user uses them.

## Local storage format

Each notebook is a folder package; one small database indexes them all. A notebook can be shared as a single `.bnote` file (the folder zipped).

- `manifest.json` — title, cover, paper, page order, version.
- `pages/<page-id>.log` — every change as append-only binary records (Protocol Buffers).
- `pages/<page-id>.snap` — compacted copy, rewritten in the background when the log passes about 256 KB.
- `assets/` — images, PDFs, audio, named by content hash (stored once).
- `thumbs/` — page thumbnails and the cover.

The index database (notebooks, folders, favorites, tags, search index, backup state) can always be rebuilt from the packages. Records carry checksums; a half-written record is dropped on next open. Snapshots are written to a temp file and renamed. Pages render into 256 px tiles cached in memory and on disk. Files live in app storage by default; the library can be moved to a user-picked folder.

## Editor toolbar

Layout from the Editor design: navigation left, writing tools middle, panels and page actions right. Customizable: long-press a tool to add, remove or move it.

**General rules:** buttons 38 × 34, 20 px icons; selected tool gets the light green fill; tapping a selected tool opens its options row; each pen-type tool remembers its color and size, up to 6 presets; stylus side button swaps two favorite tools; toolbar can sit top, bottom or left.

**Left: navigation**

| Tool | Status | Priority | How it should work |
| --- | --- | --- | --- |
| Page thumbnails | In design | MVP | Side panel with every page. Drag to reorder, long-press for the page menu. Ctrl+\\ |
| Search | In design | MVP | Typed text, PDF text and recognized handwriting in this notebook; hits highlighted. |
| Outline and bookmarks | In design | 1.0 | PDF outline plus bookmarked pages. |
| Read-only lock | New, in design | 1.0 | Turns off all tools for scrolling and presenting. |

**Middle: writing tools**

| Tool | Status | Priority | How it should work |
| --- | --- | --- | --- |
| Lasso | In design | MVP | Free-form or rectangle; ink only or everything. Opens the selection menu. |
| Pen | In design | MVP | Fountain, ballpoint, brush. Pressure and tilt. Hold at stroke end to snap to line or shape. |
| Highlighter | New, in design | MVP | Draws under the ink. Straight-line mode by default. Own presets. |
| Eraser | In design | MVP | Stroke, precise, highlighter-only. Optional auto-switch back. |
| Ruler and protractor | New, in design | 1.0 | Two-finger ruler; strokes along it come out straight; live angle. |
| Text | In design | MVP | Text boxes with font, size, bold, lists, color. Searchable. |
| Image | In design | MVP | Insert, crop, rotate, round corners. Downscaled to screen size on insert. |
| Shapes | In design | MVP | Line, arrow, rectangle, ellipse, triangle, star, fill. Stay editable. |
| Stickers | In design | 1.0 | Local packs; any selection can become a sticker. |
| Sticky note | In design | 1.0 | Colored note with ink or text; collapsible. |
| Tape | New, in design | 1.0 | Strip that covers ink; tap to reveal or hide. For studying. |
| Laser pointer | In design | 1.0 | Fading dot or trail; never saved. |
| Audio recording | In design | 1.0 | Timestamps on strokes; tap ink to play from that moment. |
| Zoom window | New | Later | Magnified writing strip at the bottom. |
| Table | New | Later | Grid; each cell takes ink or text. |
| Link | New | Later | Box linking to a page, notebook or web address. |
| Eyedropper | New | Later | Picks a color from the page. |

**Right: panels and page actions**

| Tool | Status | Priority | How it should work |
| --- | --- | --- | --- |
| Browser | In design | 1.0 | Split-screen browser. Ctrl+B. |
| ChatGPT | In design | 1.0 | ChatGPT panel. Ctrl+Alt+Right Shift. |
| Add page | In design | MVP | Tap: page after current, same paper. Long-press: template, blank or PDF pages. |
| Scan document | New, in design | 1.0 | Camera scan with edge detection; OCR on the device. |
| Export and share | In design | MVP | Opens the Export PDF dialog; also image and `.bnote`. |
| More | In design | MVP | Notebook settings, page size, customize toolbar, undo history. |

Undo and redo stay in the floating box, plus two-finger and three-finger taps.

## Object context menus

One dark pill (#2A2A2A, ~34 px) above the selection, flipping below when there is no room. At most six items plus More (More lists shortcuts on the right). Words, not icons, except color dots. No accent color. Handles do resize and rotate. Every action can be undone; Delete shows a 5-second Undo bar instead of a confirmation. Opens on lasso, finger long-press, stylus side button, or right-click.

| Object | Pill items | Under More / notes |
| --- | --- | --- |
| Ink selection | Copy, Duplicate, Color, Convert to text, Ask ChatGPT, Delete | Cut, Straighten, Change thickness, Save as sticker, Move to page, Add link, Bring to front, Send to back, Group, Take screenshot |
| Text box | Edit, Style, Copy, Duplicate, Ask ChatGPT, Delete | Box style, Lock |
| Image | Crop, Replace, Copy, Duplicate, Ask ChatGPT (only when images may be sent), Delete | Rotate 90°, flip, Corner radius, border, Recognize text, Set as page background, Save image, Lock |
| Shape | Line color, Fill, Line style, Copy, Duplicate, Delete | Convert to ink, Lock, order, group |
| Sticky note | Color, Collapse, Copy, Duplicate, Delete | Add to all pages |
| Tape | Reveal, Reveal all on page, Hide all on page, Color, Delete | A plain tap also reveals |
| Audio clip | Play, Rename, Delete | Export audio (M4A) |
| Web clip | Open source, Copy, Duplicate, Delete | Show or hide source link, Convert to plain text |
| Page | Add before, Add after, Duplicate, Change template, Bookmark, Delete | Rotate, Copy or move to notebook, Export page, Clear page, Ask ChatGPT about this page. PDF pages add Show original and Flatten annotations (export only) |
| Notebook | Open in new tab, Rename, Favorite, Change cover, Move to folder, Delete | Duplicate, Export, Back up now, Include in backups |
| Document tab | Close, Close other tabs, Pin tab, Move to new window | — |

## PDF import and export

Any PDF can become a new notebook or be added to an existing one as new pages; any notebook can be exported as a PDF. Both run on the device with PDFium; the original PDF is never changed.

**Where import starts:** Library "+ New" → Import PDF; Android "Open with" and "Share to BetterNotes"; Editor long-press Add page → Insert PDF pages, or More → Import PDF; drag a PDF onto the library or a page.

**Import dialog**

| Option | Default | How it should work |
| --- | --- | --- |
| Import as | New notebook | Or "Add to a notebook": notebook picker and insert position (after current page, start, end). |
| Pages | All | Or a range like 1–3, 7. Tap thumbnails to leave pages out. |
| Title | PDF file name | New notebook only. |
| Cover | First page of the PDF | Or any cover from New notebook. |
| Keep PDF links and outline | On | Links stay tappable; outline fills the Outline panel. |
| Recognize text in scanned pages | On | On-device OCR in the background. |
| Include in backups | On | Same as for new notebooks. |

Import speed: the notebook opens when the first page is drawn; the rest is indexed in the background. The PDF is stored once by content hash. Pages render as tiles on demand, so a 500-page PDF opens like a 5-page one. Passwords are asked once and never stored.

**Export dialog**

| Option | Default | How it should work |
| --- | --- | --- |
| Pages | Whole notebook | Or current page, a range, or pages selected in the pages panel. |
| Page backgrounds | On | Off exports ink on white. |
| Annotations | Flattened | Or Editable: standard PDF annotations other apps can change. |
| Links and outline | On | Page links, web links, bookmarks become PDF links and bookmarks. |
| Tape | Revealed | Or Covered, for practice sheets. |
| Paper size | As in notebook | Or fit to A4 or Letter. |
| Quality | Standard | Ink as vectors, images at 150 dpi. High keeps images at full size. |
| File name | Notebook title and date | Editable. |
| Then | Share | Share sheet, Save to folder, or Print. |

Export speed: ink written as vectors; PDF-origin pages reuse the original PDF page; export runs in the background. Also: single-page export, multi-notebook export from library select mode (zipped), Print through the same pipeline.

## Backups

Versioned snapshots of the library written to one or more targets. Never sync back. Restore is always explicit.

1. List what changed since the last snapshot using the page logs.
2. Split changed data into content-hashed chunks; skip chunks the target has.
3. Compress, and if enabled encrypt on the device (AES-256-GCM, key via Argon2id from a passphrase that is never stored in the cloud).
4. Write the snapshot file last; unfinished snapshots are ignored.
5. Prune snapshots beyond "Versions to keep" and unused chunks.

| Target | Priority | Notes |
| --- | --- | --- |
| Local folder | MVP | Any folder via Android's folder picker, including SD cards. |
| USB drive | 1.0 | Copies the latest snapshot when a picked drive is plugged in. |
| Google Drive | MVP | Visible "BetterNotes Backups" folder, narrow "files this app created" scope. |
| OneDrive | 1.0 | App folder only. |
| Dropbox | 1.0 | App folder only. |
| WebDAV and Nextcloud | 1.0 | Address, username, app password. |
| Network share (SMB) | Later | Home NAS. |
| S3-compatible | Later | Bucket, key, secret. |

Service sign-ins are not a BetterNotes account; tokens stay in Android encrypted storage. Schedule: manual, on close, hourly, daily at a time, weekly; conditions Wi-Fi only, charging, skip on low battery; backups pause while the pen is on the screen. Restore: browse snapshots by date, restore one, some or all notebooks; restored notebooks come back as copies unless Replace is chosen; a new device restores with target plus passphrase. The library sidebar shows the last backup time; an accent dot marks notebooks not yet backed up.

## ChatGPT panel and integrated browser

Both load only when first opened and sit beside the page.

**ChatGPT (Ctrl+Alt+Right Shift):** user connects their own account (see open question 1). "Can read": Selection, This page, Notebook (whole notebook asks each time). Handwriting is recognized on the device and sent as text; images and PDF pages only if allowed. Nothing leaves the device before Send. Edits come back as tracked suggestions (red strikethrough, underlined insertions) with Accept all or one by one; "apply without review" off by default. Quick chips: Summarize, Fix spelling, Translate, Make flashcards, Explain. History on the device only. Replies stream; the pen is never blocked.

**Browser (Ctrl+B):** System WebView in its own process. Split view by default, or floating, or a tab. Select text or images → Add to page or drag; clips keep a source link. Ask ChatGPT from the selection menu. Reader mode. Tabs per notebook. Tracker and ad blocking on, DuckDuckGo default, optional cookie clearing. Browsing data is never backed up unless asked.

## Settings and screens from the designs

| Design artboard | Screen | Notes |
| --- | --- | --- |
| Library | Documents, Favorites, Recent, Templates, Trash | 124 × 156 covers; "+ New" menu (Notebook, Import PDF, Import image, Scan, Folder). |
| New notebook | Create dialog | Title, cover, paper, size, orientation, include in backups. |
| Editor | Notebook editor | Toolbar as above. |
| Selection menu | Lasso selection with menu | More open; Color opens a color row. |
| Context menus | Reference sheet | Pill for every object type. |
| Integrated browser | Browser panel | Split view. |
| ChatGPT panel | ChatGPT panel | Tracked edits plus review bar. |
| Start animation | Launch screen | BETTERNOTES + "Better than good", repeating glint until loaded, one pass minimum, loading bar. Off switch in Appearance. |
| Import PDF | Import dialog | New notebook or add to notebook, page picker. |
| Export PDF | Export dialog | Live preview, options, Print / Save / Share. |
| Settings · Appearance | Theme, colors, layout, text and paper, app icon | Includes "Show start animation". |
| Settings · Backup | Status, cloud, local, schedule, what to back up | |
| Settings · Writing & Pages | Pen presets, stylus and touch, pen, eraser, pages | Palm rejection and "stylus only draws" matter most. |
| Settings · ChatGPT & Browser | Account, permissions, history, browser, privacy | |
| Settings · Keyboard & Gestures | Shortcut list | Tap to record; conflicts shown at once. |

Still to design: Storage & Privacy screen, About screen, first-run screen, restore flow.

## Building with AI agents

See `AGENTS.md` sections 7 and 8. Instructions live only in `AGENTS.md`; state lives in `docs/STATUS.md`; the feature list in `docs/TASKS.md`; decisions in `docs/decisions/`.

## Roadmap

Six phases. Each ends at a gate measured on the reference tablet. Durations are not set. Gates are tracked as
hardware checks in `docs/TASKS.md` and do not block work on later features (decision 0020).

| Phase | Content | Gate to pass before the next phase |
| --- | --- | --- |
| M0 · Ink engine spike | AGENTS.md and handoff files, low-latency canvas, pen and eraser, save and reload a page | Ink latency ≤ 20 ms on the reference tablet |
| M1 · MVP notebook app | Library, new notebook, tabs, MVP tools and menus, page-log storage, thumbnails, undo | Start, open and flip targets pass in CI |
| M2 · PDF, search and export | PDF import and annotation, search with on-device handwriting recognition, export and share | Search under 150 ms across 1,000 notebooks |
| M3 · Backups | Local folder and Google Drive, schedule, encryption, snapshot browser and restore | A full restore works on a clean device |
| M4 · Browser and ChatGPT | Ctrl+B browser with clipping, ChatGPT panel with tracked edits | Both panels add nothing to cold start |
| M5 · 1.0 release | 1.0 toolbar tools, other backup targets, remaining settings, accessibility, final speed pass | All speed targets green |

## Open questions

Each has a default the plan already assumes.

1. **ChatGPT sign-in.** OpenAI may not allow "Sign in with ChatGPT" for other apps. Default fallback: the user pastes their own OpenAI API key.
2. **Start animation versus speed.** A 1.8 s pass makes start-up at least 1.8 s. Default: shorten to about 0.8 s and skip on warm starts.
3. **Devices.** Answered 2026-11-27: Android 10+, tablets first, phones supported with a compact layout (decision 0004). Tuned for S Pen and USI 2.0.
4. **Handwriting languages.** Default: German and English, more on demand. Latin?
5. **Importing from Goodnotes.** Default: import PDFs exported from Goodnotes.
6. **Google Drive folder.** Default: visible "BetterNotes Backups" folder.
7. **Pricing and source.** Answered 2026-11-27: free, source code private (docs/decisions/0002). Changed 2026-12-01: free and open source under Apache-2.0 (docs/decisions/0017).
8. **New tools for 1.0.** Default: highlighter, read-only lock, tape, ruler, scan in 1.0; zoom window, table, link, eyedropper later.
