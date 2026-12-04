# M2-T13e · Handwriting search scoring by notebook page

Added optional page-query scoring to the local handwriting evaluator. It combines recognized words from each
page's lines and reports recall and false hits by corpus against predefined queries. See
[the evaluator instructions](../../tools/handwriting/README.md#search-queries-on-notebook-pages) for input formats.

The nine Python evaluator tests pass. They cover queries spanning lines, German search folding, empty recognition,
false hits and invalid input. The baseline Android `check` stopped during configuration because the SDK was
unavailable. The reference-tablet samples and model comparison are tracked in M2-T13d.
