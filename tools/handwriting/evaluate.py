"""Compare local handwriting recognizers on a TSV of line images and ground truth."""

import argparse
import csv
import hashlib
import json
import math
import os
import statistics
import time
import unicodedata
from collections import defaultdict
from pathlib import Path

os.environ["ORT_DISABLE_TELEMETRY"] = "1"

import numpy as np
import onnxruntime as ort
import yaml
from PIL import Image


MODELS = {
    "tiny": (
        "2612ab37152ae0a677521bae4e1e3d4fb4cf7c30",
        "9ef676d6ed3c88256a2d92c640c44f25b0c40947e111b14b8be8f594091563e6",
        "66170210bad538e83fff3c4a3867e547d6bf20b50d64b20347c4b913f3034ea1",
    ),
    "small": (
        "b8f84f0b80c529de40b4fbb3544b84fa7233a513",
        "5435fd747c9e0efe15a96d0b378d5bd157e9492ed8fd80edf08f30d02fa24634",
        "ab078671bb49f06228eadccd34f1bb501e157f7a047095ffb943ba81512c77d1",
    ),
}
GERMAN_MODEL = (
    "6241c1ff0fd42725e0dc46fcd3217469cac851bb",
    "b576a0a1281b9be46b2574028b75575e041b7d7cb650f063886e733467cc1499",
    "4ebd69d9d27b398ea3997b031318accc13123f6a8950def1fedc6e364cb758fa",
)
INRIA_MODEL = (
    "a1407c6f95a480177421d289d9d17df4f2e44d18",
    "8a9442932438bd8b41506f863fd59e3d9708463472e403f8e1deef78e2b5c3a4",
    "2e4a7f570276883c105eb9b12658e4ecf5fb094376d68080f56ee1e3684db39c",
)


def verify(path, expected):
    with path.open("rb") as source:
        actual = hashlib.file_digest(source, "sha256").hexdigest()
    if actual != expected:
        raise ValueError(f"Checksum mismatch: {path}")


def image_tensor(path):
    with Image.open(path) as image:
        height = 48
        width = min(3200, math.ceil(image.width * height / image.height))
        pixels = np.asarray(image.convert("RGB").resize((width, height), Image.Resampling.BILINEAR), dtype=np.float32)
    tensor = np.zeros((1, 3, height, max(320, width)), dtype=np.float32)
    tensor[0, :, :, :width] = pixels[:, :, ::-1].transpose(2, 0, 1) / 127.5 - 1
    return tensor


def german_image_tensor(path, config):
    with Image.open(path) as image:
        height = config["image_height"]
        width = min(config["max_width"], math.ceil(image.width * height / image.height))
        content_height = max(1, min(height, round(width * image.height / image.width)))
        pixels = np.asarray(
            image.convert("L").resize((width, content_height), Image.Resampling.BILINEAR), dtype=np.float32
        )
    stride = config["output_stride"]
    padded_width = math.ceil(width / stride) * stride
    tensor = np.ones((1, 1, height, padded_width), dtype=np.float32)
    top = (height - content_height) // 2
    tensor[0, 0, top:top + content_height, :width] = pixels * config["preprocessing"]["scale"]
    return tensor


def inria_image_tensor(path):
    height, margin = 96, 16
    with Image.open(path) as image:
        width = max(1, round(image.width * height / image.height))
        rgb = image.convert("RGB").resize((width, height), Image.Resampling.BILINEAR)
        pixels = np.asarray(rgb, dtype=np.float32) / 255
    tensor = np.zeros((1, 3, height, width + 2 * margin), dtype=np.float32)
    tensor[0, :, :, margin:-margin] = 1 - pixels.transpose(2, 0, 1)
    return tensor


def decode(logits, alphabet):
    if logits.ndim != 3 or logits.shape[0] != 1 or logits.shape[-1] != len(alphabet):
        raise ValueError(f"Unexpected model output shape {logits.shape}")
    result = []
    previous = 0
    for symbol in logits[0].argmax(axis=-1):
        if symbol != 0 and symbol != previous:
            result.append(alphabet[symbol])
        previous = symbol
    return "".join(result)


def normalize(text):
    return " ".join(unicodedata.normalize("NFC", text).split())


def edit_distance(expected, actual):
    costs = list(range(len(actual) + 1))
    for row, left in enumerate(expected, 1):
        next_costs = [row]
        for column, right in enumerate(actual, 1):
            next_costs.append(min(next_costs[-1] + 1, costs[column] + 1, costs[column - 1] + (left != right)))
        costs = next_costs
    return costs[-1]


def search_words(text):
    # Mirror the app's Latin search folding and letter/number word boundaries.
    folded = unicodedata.normalize("NFD", text.lower().replace("ß", "ss"))
    tokens = "".join(char if char.isalnum() else " " if not unicodedata.combining(char) else "" for char in folded)
    return tokens.split()


def load_page_queries(path, samples):
    page_corpora = {}
    for sample, _ in samples:
        page_id = sample.get("page_id")
        if page_id and page_corpora.setdefault(page_id, sample["corpus"]) != sample["corpus"]:
            raise ValueError(f"Page {page_id!r} belongs to more than one corpus")

    queries = defaultdict(dict)
    with path.open(encoding="utf-8", newline="") as records:
        reader = csv.DictReader(records, delimiter="\t")
        if not {"page_id", "query", "expected"}.issubset(reader.fieldnames or []):
            raise ValueError("Page query TSV requires page_id, query and expected columns")
        for row in reader:
            page_id = row["page_id"]
            if not page_id or page_id not in page_corpora:
                raise ValueError(f"Unknown page_id {page_id!r} at query row {reader.line_num}")
            prefixes = tuple(sorted(set(search_words(row["query"] or ""))))
            if not prefixes or row["expected"] not in ("hit", "miss"):
                raise ValueError(f"Query row {reader.line_num} needs a word and an expected value of hit or miss")
            if prefixes in queries[page_id]:
                raise ValueError(f"Duplicate query for page {page_id!r} at row {reader.line_num}")
            queries[page_id][prefixes] = row["expected"] == "hit"
    if not queries:
        raise ValueError("At least one page query is required")
    return {page_id: (page_corpora[page_id], entries) for page_id, entries in queries.items()}


def score_page_queries(page_queries, words_by_page):
    by_corpus = {}
    for page_id, words in words_by_page.items():
        corpus, entries = page_queries[page_id]
        counts = by_corpus.setdefault(corpus, {
            "pages": 0, "hits": 0, "missed_hits": 0, "false_hits": 0, "correct_misses": 0,
        })
        counts["pages"] += 1
        for prefixes, expected in entries.items():
            found = all(any(word.startswith(prefix) for word in words) for prefix in prefixes)
            if expected:
                counts["hits" if found else "missed_hits"] += 1
            else:
                counts["false_hits" if found else "correct_misses"] += 1
    for counts in by_corpus.values():
        positive = counts["hits"] + counts["missed_hits"]
        negative = counts["false_hits"] + counts["correct_misses"]
        counts["recall"] = counts["hits"] / positive if positive else None
        counts["false_hit_rate"] = counts["false_hits"] / negative if negative else None
    return by_corpus


def evaluate_paddle(tier, model_dir, inputs, page_queries=None):
    revision, weights_hash, config_hash = MODELS[tier]
    weights = model_dir / tier / "inference.onnx"
    config = model_dir / tier / "inference.yml"
    verify(weights, weights_hash)
    verify(config, config_hash)
    alphabet = [""] + yaml.safe_load(config.read_text(encoding="utf-8"))["PostProcess"]["character_dict"] + [" "]
    return evaluate(weights, config, revision, alphabet, inputs, page_queries=page_queries)


def evaluate_german(root, samples, page_queries=None):
    revision, weights_hash, config_hash = GERMAN_MODEL
    weights = root / "de-htr-v2/model.onnx"
    config_path = root / "de-htr-v2/config.json"
    verify(weights, weights_hash)
    verify(config_path, config_hash)
    config = json.loads(config_path.read_bytes())
    inputs = [
        (sample, german_image_tensor(path, config)) for sample, path in samples if sample["corpus"].startswith("de-")
    ]
    if not inputs:
        raise ValueError("The German specialist requires German samples")
    return evaluate(weights, config_path, revision, [""] + list(config["alphabet"]), inputs, page_queries=page_queries)


def evaluate_inria(root, samples, page_queries=None):
    revision, weights_hash, config_hash = INRIA_MODEL
    weights = root / "inria-htr/htr-small-fp32.onnx"
    config_path = root / "inria-htr/codec.json"
    verify(weights, weights_hash)
    verify(config_path, config_hash)
    config = json.loads(config_path.read_bytes())
    alphabet = [""] * config["classes"]
    for symbol, index in config["caracteres"].items():
        alphabet[index] = symbol
    inputs = [(sample, inria_image_tensor(path)) for sample, path in samples]
    return evaluate(weights, config_path, revision, alphabet, inputs, class_axis=1, page_queries=page_queries)


def evaluate(weights, config, revision, alphabet, inputs, class_axis=-1, page_queries=None):
    options = ort.SessionOptions()
    options.intra_op_num_threads = 1
    session = ort.InferenceSession(str(weights), sess_options=options, providers=["CPUExecutionProvider"])
    input_name = session.get_inputs()[0].name
    session.run(None, {input_name: inputs[0][1]})
    by_corpus = defaultdict(list)
    words_by_page = defaultdict(set)
    for sample, tensor in inputs:
        started = time.perf_counter()
        logits = session.run(None, {input_name: tensor})[0]
        actual = normalize(decode(np.moveaxis(logits, class_axis, -1), alphabet))
        elapsed = (time.perf_counter() - started) * 1000
        expected = normalize(sample["text"])
        words = search_words(actual)
        page_id = sample.get("page_id")
        if page_queries and page_id in page_queries:
            words_by_page[page_id].update(words)
        # A query is one recorded prefix per distinct reference word of four letters or more.
        prefixes = sorted({word[:4] for word in search_words(expected) if len(word) >= 4})
        by_corpus[sample["corpus"]].append({
            "id": sample["id"],
            "characters": len(expected),
            "errors": edit_distance(expected, actual),
            "exact": actual == expected,
            "prefixes": len(prefixes),
            "found": sum(any(word.startswith(prefix) for word in words) for prefix in prefixes),
            "ms": round(elapsed, 2),
        })

    summary = {}
    for corpus, rows in sorted(by_corpus.items()):
        summary[corpus] = {"samples": len(rows), "median_ms": round(statistics.median(row["ms"] for row in rows), 2)}
        for metric in ("characters", "errors", "exact", "prefixes", "found"):
            summary[corpus][metric] = sum(row[metric] for row in rows)
    result = {
        "revision": revision,
        "model_bytes": weights.stat().st_size,
        "metadata_bytes": config.stat().st_size,
        "summary": summary,
        "samples": by_corpus,
    }
    if page_queries is not None:
        result["page_search"] = score_page_queries(page_queries, words_by_page)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path, help="directory containing the model folders")
    parser.add_argument("manifests", nargs="+", type=Path, help="TSV files with id, corpus, image and text columns")
    parser.add_argument("--page-queries", type=Path, help="TSV of page_id, query and expected (hit or miss)")
    model = parser.add_mutually_exclusive_group()
    model.add_argument("--german-specialist", action="store_true", help="compare DE·HTR v2 on the German samples")
    model.add_argument("--inria-specialist", action="store_true", help="compare Inria's multilingual HTR model")
    args = parser.parse_args()
    ort.disable_telemetry_events()
    samples = []
    for manifest in args.manifests:
        with manifest.open(encoding="utf-8", newline="") as records:
            for sample in csv.DictReader(records, delimiter="\t"):
                samples.append((sample, manifest.parent / sample["image"]))
    if not samples:
        parser.error("at least one sample is required")
    try:
        page_queries = load_page_queries(args.page_queries, samples) if args.page_queries else None
    except (OSError, ValueError) as error:
        parser.error(str(error))
    if args.german_specialist:
        results = {"de-htr-v2": evaluate_german(args.root, samples, page_queries)}
    elif args.inria_specialist:
        results = {"inria-htr": evaluate_inria(args.root, samples, page_queries)}
    else:
        inputs = [(sample, image_tensor(path)) for sample, path in samples]
        results = {tier: evaluate_paddle(tier, args.root, inputs, page_queries) for tier in MODELS}
    print(json.dumps(results, indent=2))


if __name__ == "__main__":
    main()
