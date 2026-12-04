# 0019 — Measure pen-to-pixel latency with high-speed video

- **Date:** 2026-12-02
- **Status:** Procedure documented (M0-T6a). Reference-tablet result pending (M0-T6).

## Decision

Film a real stylus touching the reference tablet and the first visible ink from that stroke in the same clip.
The interval includes pen input, app rendering and display scanout. App timestamps can help investigate a slow
result after the measurement.

## Setup

1. Install a locally signed release build of the commit under test. Record the commit, tablet model, Android
   build, stylus model, display refresh rate used, brightness and power mode. Use the same settings for a
   before-and-after comparison. Keep the tablet unplugged, turn off battery saver and close other apps.
2. Open a local notebook with blank, light paper. Use a dark, medium-width ballpoint pen at the page's default
   zoom. Record orientation and pen width. Make five short warm-up strokes, then use clear areas of the page
   for the measured strokes.
3. Use a tripod and a high-speed camera that captures at least 240 distinct frames per second. Use 480 fps or
   faster if the first run cannot resolve the gate. Use a mode with a known capture cadence and exposure
   duration. Slow-motion playback time and interpolated frames can give the wrong interval. Lock focus and
   exposure and use steady light without glare.
4. Position the camera at a shallow angle where the gap under the nib and the first ink beside it are both
   visible. With a rolling-shutter camera, align the contact point and the area where ink first appears along
   the same sensor row. Take a short clip and confirm that both events and their preceding frames are clear.

## Collect and score 30 strokes

Make ten short strokes in each of the top, middle and bottom thirds of the visible paper. Reposition the
camera between groups to preserve a clear view and sensor alignment. Pause with the tip off the glass between
strokes. Start each stroke on clear paper and move the pen so the first ink can be seen beside the nib. Use
the same stroke direction and similar speed throughout.

For each trial, mark frame `C` as the first frame showing physical nib contact and frame `I` as the first frame
showing any ink from that stroke. Check that the preceding frames show the gap and clear paper, respectively.
Record the clip name and both frame numbers. Reject and replace a trial if the contact or ink is occluded or
ambiguous, the relevant frames are missing or duplicated, or the ink and contact fall on different sensor rows
with a rolling shutter. Record each rejection and its reason. If `I` is earlier than `C`, review the footage
for pre-contact ink and record the anomaly separately before repeating the trial. Keep all readable trials
with `I` at or after `C` regardless of timing.

For a capture rate of `F` frames per second and exposure duration `E` in milliseconds, calculate:

```text
frame interval = 1000 / F ms
estimate = (I - C) × frame interval
uncertainty = frame interval + E
lower bound = max(0, estimate - uncertainty)
upper bound = estimate + uncertainty
```

Each event falls between the start of its last absent exposure and the end of its first present exposure.
For example, at 480 fps with 0.5 ms exposure, a gap of seven frames gives an estimate of 14.6 ms and bounds
of 12.0–17.2 ms. Use unrounded values to compare with the target.

## Report the result

- **Pass:** All 30 upper bounds are at or below 20 ms.
- **Fail:** At least one lower bound exceeds 20 ms.
- **Inconclusive:** The remaining cases have at least one interval that crosses 20 ms. Repeat with faster
  capture or a shorter exposure and report both runs.

Record the setup, capture rate and exposure, valid and rejected counts, median and worst estimate, largest
upper bound and gate outcome in `docs/STATUS.md` for the baseline. For a draw-path change, run the base and
candidate with the same setup and put both results in the change's `docs/log/` entry. Keep the frame notes
and raw clips locally. Use purpose-written strokes for the test.
