# BetterNotes

A fast, local-first Android app for handwritten notes. **Tablet first**, and it works on phones too.
Black and dark green, small controls, no account, no server of ours. Free and open source under the
[Apache License 2.0](LICENSE).

> **Status: pre-alpha.** The editor, library, PDF import, links and outline, and search work and are covered by
> tests. There is no release yet, several device checks are still open, and the file format may still change
> (with a migration). See [docs/STATUS.md](docs/STATUS.md) for exactly where things stand.

<p>
  <img src="app/src/test/screenshots/notebook-search.png" alt="Searching inside a notebook on a tablet" width="560">
  <img src="app/src/test/screenshots/phone-notebook-search.png" alt="Searching inside a notebook on a phone" width="150">
</p>

## What it is

- **Local-first.** Notebooks are folders on the device. It works fully offline. Cloud is only for backups you start
  yourself; nothing syncs both ways.
- **Fast above everything else.** Pen tip to ink in 20 ms or less, pan and zoom at the display refresh rate, search
  over 1,000 notebooks in 150 ms. The full budget is in [AGENTS.md](AGENTS.md) section 2.
- **Handwriting, typed text, pictures, shapes and PDFs.** Import a PDF and write on it. Links and the outline
  keep working. Search finds titles, typed text and the text inside PDFs.
- **No telemetry, no analytics, no built-in AI.** Two optional helpers are planned: an integrated browser and a
  ChatGPT panel that uses your own account and only sends when you press Send.

The product plan is in [docs/PLAN.md](docs/PLAN.md), the designs in [docs/design](docs/design/README.md), and the
feature list in [docs/TASKS.md](docs/TASKS.md).

## Build it

You need JDK 21 or newer and the Android SDK (platform 37.2, NDK 29.0.14206865, CMake 4.1.2). Put
`sdk.dir=...` in `local.properties` (it is not committed). The first build downloads PDFium and checks its SHA-256.

```bash
sdkmanager --install "platforms;android-37.2" "ndk;29.0.14206865" "cmake;4.1.2"
./gradlew assembleDebug          # build
./gradlew installDebug           # install on a connected device
./gradlew check                  # what CI runs: lint, unit tests, module graph
./gradlew :app:verifyRoborazziDebug   # screenshot tests
```

All commands, including the device tests and benchmarks, are in [AGENTS.md](AGENTS.md) section 4.

## Work on it, with or without an AI agent

Contributions from people and from AI coding agents are welcome. This repository is set up so an agent can pick up
a feature with no chat history:

1. Read [AGENTS.md](AGENTS.md). It is the single source of rules for every agent and every person. `CLAUDE.md`,
   `GEMINI.md`, `.github/copilot-instructions.md` and `.cursor/rules/agents.mdc` only point there.
2. Read [docs/STATUS.md](docs/STATUS.md), then pick an open feature in [docs/TASKS.md](docs/TASKS.md).
3. Follow [CONTRIBUTING.md](CONTRIBUTING.md): claim the feature, build it, try it on an emulator or a device, open a pull request.

Please also read the [Code of Conduct](CODE_OF_CONDUCT.md). Report security problems privately, as described in
[SECURITY.md](SECURITY.md).

## Project layout

| Module | What it does |
| --- | --- |
| `app` | The activity, navigation and wiring |
| `library` | Notebook library, folders, import, library search |
| `editor` | Page editor, toolbar, panels, notebook search |
| `ink` | Low-latency canvas and tools (the speed-critical part) |
| `pdf` | PDFium engine through JNI |
| `core-model`, `core-storage` | Notebook model, page logs, files, search index |
| `design` | Every color, size and component |
| `settings`, `backup`, `browser`, `chatgpt` | Settings, and parts that are still empty or planned |

The rules for which module may use which are enforced by `./gradlew verifyModuleGraph`.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE). Third-party components and their licenses are
listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The license does not grant rights to the BetterNotes
name or app icon beyond describing where the software comes from (Apache-2.0 section 6).
