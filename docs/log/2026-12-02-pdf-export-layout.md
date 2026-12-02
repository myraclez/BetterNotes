# M2-T17c — PDF export page layout

The PDF module now plans selected pages in notebook order. Original-size export keeps each page's dimensions.
A4 and Letter match the source orientation and center the content with a uniform scale. Square pages use
portrait sheets. The same transform covers PDF backgrounds and notebook content.

The PDFium writer and export UI are follow-up tasks. The planner uses notebook metadata and paper sizes
already in the project.

`./gradlew assembleDebug check :app:verifyRoborazziDebug assembleRelease` passed. Six JVM tests cover mixed
paper and PDF pages, order, A4, Letter, centering and input validation. Tablet benchmarks remain pending.
