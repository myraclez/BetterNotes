## What and why

<!-- What changed, why, and which feature in docs/TASKS.md it belongs to (for example EXP-2). One feature per pull request; a big feature may take several. -->

## How I tested it

<!-- Commands you ran, and the emulator or device you tried it on and what you saw. Say honestly what you could not test (for example "emulator only, no stylus"). -->

## Definition of done

- [ ] `./gradlew check` passes
- [ ] `./gradlew :app:verifyRoborazziDebug` passes (screenshots re-recorded only for intended design changes, and included)
- [ ] `./gradlew assembleRelease` passes
- [ ] New code has unit tests
- [ ] Tried by hand on an emulator or a device
- [ ] Speed-relevant change: numbers are in the description or the log entry if I could measure them (hardware not required)
- [ ] A new file in `docs/log/`, feature state updated in `docs/TASKS.md`, `docs/STATUS.md` only if the current state changed
- [ ] A decision file in `docs/decisions/` if a library, file format or architecture rule changed
- [ ] No secrets, keystores or personal data (names, e-mail addresses, device identifiers) in the change
- [ ] I read `AGENTS.md`. If an AI agent wrote part of this, I reviewed it and say so here: <!-- yes / no -->
