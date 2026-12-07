# 0020 · Plan work as a feature list, check on an emulator

- **Date** 2026-12-06
- **Status** Accepted
- **Task** none (workflow change by the maintainer)

Until now `docs/TASKS.md` split every milestone into numbered tasks of about one hour (`M2-T17a`, `M2-T17b`, ...),
each with fixed acceptance criteria, and many tasks waited in a `needs device` state for a check on the reference
tablet. With more contributors and their agents that did not work well: someone had to plan every step ahead,
small tasks collided, and contributors without the tablet could not finish anything.

Decision:

- `docs/TASKS.md` lists **features** the app still needs, grouped by area, with a stable ID (`EXP-2`), a state
  (`open`, `claimed #<issue>`, `done`), a short "Done when" in user terms, pointers to the plan, designs and
  decisions, and the features it builds on. Whoever claims a feature plans its steps in the issue or pull request.
  A feature may land in several pull requests.
- A feature is checked by hand on an **emulator or any device**. Debug builds include `x86_64` (decision 0012), so
  the app and the PDFium tests run on a normal emulator.
- The speed budget in `AGENTS.md` section 2 stays. Measurements that need real hardware (pen latency, frame times,
  allocations, the search speed on the reference tablet) move to a "Hardware checks" list. They never block a
  feature; a regression they find is fixed before new features in that area.
- The phase gates in `docs/PLAN.md` → Roadmap (measured on the reference tablet) become hardware checks too.
  Features of a later phase may start before an earlier gate is measured, as decision 0002 already allowed for M1.
- The old numbered tasks are kept unchanged in `docs/archive/TASKS-M0-M2.md`, because code comments, log files and
  pull requests cite their IDs.

Trade-off: a speed regression can now reach `main` before anyone measures it on the tablet. The hard rules (nothing
heavy on the main thread, no allocations on the ink path, optional parts load on first use) catch most of these early; the benchmark
module (DEV-2) makes the hardware measurement quick once someone runs it.
