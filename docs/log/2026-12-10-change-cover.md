# LIB-2 · Change a notebook cover

Open the notebook menu from the library and choose **Change cover**. The picker shares the twelve covers
with New notebook. Save updates the tile and persists the new cover. Cancel discards the selection.

A solid color replaces the thumbnail shown on a PDF notebook's cover. The notebook keeps its imported pages
and assets. Cover metadata uses the existing serialized notebook update.

Tests cover cover persistence after reload, PDF page and asset preservation, and ignoring edits to trashed
notebooks. Phone and tablet screenshots exercise the menu and picker, including Save and Cancel.

Verified with `assembleDebug`, `check`, `:app:verifyRoborazziDebug` and `assembleRelease`.
On the API 35 x86_64 emulator, changed a notebook from green to blue in the phone layout, relaunched the
app and confirmed the blue cover persisted. Checked the picker at tablet width with 1.3× font scale and
confirmed Android Back discarded a different selection.
