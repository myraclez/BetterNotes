# M2-T17d · PDF export image resolution

Normal quality sizes embedded pictures against their final dimensions in PDF points.
The tighter axis sets a uniform scale capped at 1, with each output dimension rounded down to at least one pixel.
High quality keeps the original pixel dimensions. M2-T17 still needs to call this policy from the PDF writer.

Seven focused JVM tests cover the DPI cap, aspect ratio, upscaling, High quality, rounding, and invalid input.
The Android Gradle baseline could not configure because the Android SDK was unavailable.
