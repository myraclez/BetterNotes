# M2-T20c Editable ink geometry

The PDF export layout maps saved stroke centerlines and widths to PDF points and flips the vertical axis.
The geometry retains normalized RGB and opacity. Highlighters match the editor's 40% opacity. A single
point is represented by two coincident endpoints so it can be written as a dot.

JVM tests cover scaling, margins, color, a highlighter tap and invalid strokes. Writing PDF Ink annotations
and their appearance streams remains part of M2-T20.
