# Reproduce the handwriting evaluation

Run from the repository root with Python 3.12 and the Android build prerequisites. The desktop environment uses
`numpy==2.4.4`, `onnxruntime==1.26.0`, `Pillow==12.2.0` and `PyYAML==6.0.3`. These tools and data stay outside the APK.

1. In `.gradle/handwriting-eval`, create `tiny` and `small` folders and save `inference.onnx` and `inference.yml`
   from the two pinned releases there. The evaluator checks both files against SHA-256 before loading them.
   [Tiny release](https://huggingface.co/PaddlePaddle/PP-OCRv6_tiny_rec_onnx/tree/2612ab37152ae0a677521bae4e1e3d4fb4cf7c30),
   [Small release](https://huggingface.co/PaddlePaddle/PP-OCRv6_small_rec_onnx/tree/b8f84f0b80c529de40b4fbb3544b84fa7233a513)
2. Save the two public OnHW-wordsTraj archives as `onhw-person1.zip` and `onhw-person2.zip` in the same folder.
   Use them for local non-commercial evaluation under CC BY-NC 4.0. They total about 2.06 GB. Keep the archives,
   traces, and images outside Git. Only use the published archives with the trajectory loader.
   [Fraunhofer downloads](https://www.iis.fraunhofer.de/de/ff/lv/dataanalytics/anwproj/schreibtrainer/onhw-dataset.html),
   [Dataset license](https://huggingface.co/datasets/FelixOtt/OnHW_datasets#license)
3. For the specialist comparison, save `model.onnx` and `config.json` in `de-htr-v2`, and
   `htr-small-fp32.onnx` and `codec.json` in `inria-htr`. The evaluator checks the pinned files by SHA-256.
   [DE·HTR v2 release](https://huggingface.co/naeyn/de-htr-web-v2/tree/6241c1ff0fd42725e0dc46fcd3217469cac851bb),
   [Inria ONNX conversion](https://huggingface.co/Magn1mf/pp-ocrv6-small-htr-onnx/tree/a1407c6f95a480177421d289d9d17df4f2e44d18)
4. Save Brown University's BRUSH ZIP as `brush.zip` for non-commercial research. Use the 566.6 MB archive
   linked under BRUSH dataset. Keep the trajectories and rendered lines out of Git.
   [BRUSH by Kotani, Tellex and Tompkin](https://github.com/brownvc/decoupled-style-descriptors#brush-dataset)

Run the following using the evaluation Python interpreter. `prepare.py` downloads the public scan and synthetic
stroke samples. The next steps run locally and keep the sample text and model outputs on disk.

```powershell
$evalRoot = (Resolve-Path .gradle/handwriting-eval).Path
python -B tools/handwriting/prepare.py $evalRoot --images --trajectories "$evalRoot/onhw-person1.zip" "$evalRoot/onhw-person2.zip" --brush "$evalRoot/brush.zip"
$env:BETTERNOTES_HANDWRITING_TRAJECTORIES = "$evalRoot/trajectories"
.\gradlew.bat :core-storage:testDebugUnitTest --tests '*HandwritingEvaluationTest' --rerun
Remove-Item Env:BETTERNOTES_HANDWRITING_TRAJECTORIES
python -B -m unittest discover -s tools/handwriting
$manifests = @("$evalRoot/images.tsv", "$evalRoot/trajectories/rendered.tsv")
python -B tools/handwriting/evaluate.py $evalRoot @manifests > "$evalRoot/results.json"
python -B tools/handwriting/evaluate.py $evalRoot @manifests --german-specialist > "$evalRoot/german-specialist-results.json"
python -B tools/handwriting/evaluate.py $evalRoot @manifests --inria-specialist > "$evalRoot/inria-results.json"
```

The loaded OnHW archives had SHA-256 `ca7b4cc9997b9e00b3c179c0c06b278c424af2b866d33689c8df62d50b035deb`
and `12cffc8aa815a7c9f5b7fe74fbe769d46602011176aff87c4d07cf73b33406fa` for persons 1 and 2, respectively.
The BRUSH archive had SHA-256 `a4e35bcfc65e3e1218b7c6d7d204f2e7479d1fb73cd4974d7c67a9a491ccff81`.

## Samples and scoring

- German scans use eligible line crops among rows 0 to 79 of the FH Südwestfalen dataset. English scans use up
  to two eligible handwritten lines per page from the first 25 GNHK test pages. English crops use the annotated
  word bounds, so neighboring ink and skew can affect the result. Row metadata and crops are cached locally.
  [FH Südwestfalen handwriting dataset](https://huggingface.co/datasets/fhswf/german_handwriting),
  [GNHK by Lee, Chung and Lee](https://github.com/GoodNotes/GNHK-dataset),
  [GNHK page metadata](https://huggingface.co/datasets/radhakrishnadeshpande/gnhk-pagelevel)
- German stroke lines combine three individually recorded OnHW words from validation fold 0 for each of two
  writers. The public coordinate arrays lack pen-up flags. The converter splits large point jumps and positions
  the words on a common line. The English BRUSH set takes one eligible original drawing for every seventh
  writer among the first 24 selected writers, with drawing order shuffled using a fixed seed. The converter
  uses the published end-of-stroke flags. The separate English Penpal set uses one synthetic sample per
  writing style. Each sample is written to and replayed from BetterNotes page logs before rasterization.
  [OnHW-wordsTraj by Ott et al.](https://doi.org/10.1007/s10032-022-00415-6),
  [Penpal](https://huggingface.co/datasets/breitburg/penpal)
- Paddle uses the same normalized 48 px-high line images for Tiny and Small. DE·HTR v2 uses 64 px-high grayscale
  and Inria uses 96 px-high inverted RGB with horizontal margins. All models use greedy CTC decoding. The character
  error rate is the total edit distance divided by the total number of reference characters after NFC and
  whitespace normalization. Search recall uses one four-character prefix per distinct eligible reference word,
  with case, umlaut and ß folding. Results JSON includes the sample IDs and counts. Timings are single-threaded
  desktop inference plus decoding, exclusive of image preparation and the warm-up run.

## Search queries on notebook pages

For M2-T13d, collect purpose-written or consented pages on the reference tablet. Keep the notes, line crops,
transcriptions and queries local. Make one row per line crop in the evaluation manifest, with the usual `id`,
`corpus`, `image` and `text` columns and a `page_id` shared by all lines on the same page. Give each page a unique
ID and use one corpus per page, for example `de-tablet`, `en-tablet` or `mixed-tablet`.

Before running inference, write a UTF-8 TSV with `page_id`, `query` and `expected` columns. Record both expected
hits and misses for each corpus, including common prefixes, umlauts and ß. A `hit` means every query word prefixes
a word written on the page. A `miss` means at least one query word is absent. The same query can be a hit on one
page and a miss on another. Example with tab separators:

```tsv
page_id	query	expected
mixed-01	Straß home	hit
mixed-01	Strecke	miss
```

```sh
python -B tools/handwriting/evaluate.py .gradle/handwriting-eval .gradle/handwriting-eval/page-lines.tsv \
  --page-queries .gradle/handwriting-eval/page-queries.tsv > .gradle/handwriting-eval/page-results.json
```

The evaluator checks each query against the recognized words across the whole page and uses its existing offline
Latin search folding. `page_search` reports, per corpus and model, how many pages were scored, hits, missed hits,
false hits and correct misses. Recall divides hits by expected hits. False-hit rate divides false hits by expected
misses. A rate is `null` when the corpus has no queries of that type. `--german-specialist` scores only the `de-`
corpora it processes. Use the same manifests with Paddle and `--inria-specialist` to compare German, English and
mixed-language pages. Keep the standard line-level metrics for comparison with the earlier experiments.
