# Feature list instead of small tasks

- `docs/TASKS.md` is now a feature list (decision 0020): open work from `docs/PLAN.md` grouped by area (export,
  PDF, handwriting, editor tools, library, backups, browser and ChatGPT, settings and project), each with an ID,
  state, "Done when" and "Builds on". Open old tasks were folded into features (M2-T17 → EXP-1, M2-T18 → EXP-2,
  M2-T19 → EXP-3, M2-T20 → EXP-4, M2-T13d → HW-1, M2-T13b and M2-T14 → HW-2, M2-T16 → HW-3, M2-T15 → HW-4,
  M0-T4b → DEV-1, M0-T9 → DEV-2).
- The old task tables moved unchanged to `docs/archive/TASKS-M0-M2.md`.
- `AGENTS.md`: section 8 describes picking, claiming and planning a feature; section 7 asks for a check by hand on
  an emulator or a device; section 2 keeps the speed budget but moves hardware measurements to "Hardware checks";
  section 4 explains the emulator setup.
- `CONTRIBUTING.md` has the new workflow and a copy-paste prompt for agents. Issue and pull request templates,
  `README.md`, `docs/PLAN.md` and `docs/STATUS.md` use the new terms. The open device checks in `docs/STATUS.md`
  are kept and now say which can be done on an emulator.
- Checked: documentation only, no code or build files changed. Which editor features already exist was read from
  the toolbar code (disabled buttons) and the settings screen; rows ED-9, ED-10, ED-13, ED-14 and SET-3 may be
  partly built, so whoever takes them checks the code first.
