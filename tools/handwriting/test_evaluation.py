import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import numpy as np
from PIL import Image

from evaluate import decode, edit_distance, evaluate, german_image_tensor, inria_image_tensor, load_page_queries, search_words
from prepare import join_words, split_brush_strokes


class HandwritingEvaluationTest(unittest.TestCase):
    def test_ctc_collapses_repeats_before_discarding_blanks(self):
        symbols = [1, 1, 0, 1, 2, 2, 0]
        logits = np.eye(3)[symbols][None, ...]
        self.assertEqual("aab", decode(logits, ["", "a", "b"]))

    def test_correct_scoring_for_german_diacritics(self):
        self.assertEqual(0, edit_distance("Straße", "Straße"))
        self.assertEqual(2, edit_distance("Straße", "Strasse"))
        self.assertEqual(["ubung", "grosse", "strasse"], search_words("Übung, Größe, Straße"))

    def test_page_search_scores_all_recognized_lines_and_keeps_corpora_separate(self):
        samples = [
            {"id": "1", "page_id": "mix", "corpus": "mixed-tablet", "text": "Straße"},
            {"id": "2", "page_id": "mix", "corpus": "mixed-tablet", "text": "Homework Garten"},
            {"id": "3", "page_id": "empty", "corpus": "en-tablet", "text": "Homework"},
        ]
        inputs = [(sample, np.zeros(1)) for sample in samples]
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "queries.tsv"
            path.write_text(
                "page_id\tquery\texpected\n"
                "mix\tSTRAẞ home\thit\nmix\tgarten\thit\nmix\taxle\tmiss\nmix\tneedle\tmiss\n"
                "empty\thome\thit\n",
                encoding="utf-8",
            )
            queries = load_page_queries(path, inputs)
            with patch("evaluate.ort.InferenceSession") as session, patch(
                "evaluate.decode", side_effect=["Strasse", "Homework Axle", ""],
            ):
                session.return_value.run.return_value = [np.zeros((1, 1, 1))]
                results = evaluate(path, path, "test", [], inputs, page_queries=queries)

        self.assertEqual({
            "mixed-tablet": {
                "pages": 1, "hits": 1, "missed_hits": 1, "false_hits": 1, "correct_misses": 1,
                "recall": 0.5, "false_hit_rate": 0.5,
            },
            "en-tablet": {
                "pages": 1, "hits": 0, "missed_hits": 1, "false_hits": 0, "correct_misses": 0,
                "recall": 0.0, "false_hit_rate": None,
            },
        }, results["page_search"])

    def test_page_query_input_rejects_invalid_rows(self):
        samples = [({"page_id": "page", "corpus": "de-tablet"}, None)]
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "queries.tsv"
            for rows, message in (
                ("", "At least one"),
                ("missing\tÜbung\thit\n", "Unknown page_id"),
                ("page\t...\thit\n", "needs a word"),
                ("page\tÜbung\tmaybe\n", "expected value"),
                ("page\tStraß Üb\thit\npage\tub strass\tmiss\n", "Duplicate query"),
            ):
                with self.subTest(rows=rows), self.assertRaisesRegex(ValueError, message):
                    path.write_text("page_id\tquery\texpected\n" + rows, encoding="utf-8")
                    load_page_queries(path, samples)

    def test_page_cannot_span_corpora(self):
        samples = [({"page_id": "page", "corpus": corpus}, None) for corpus in ("en-tablet", "de-tablet")]
        with self.assertRaisesRegex(ValueError, "more than one corpus"):
            load_page_queries(Path("unused.tsv"), samples)

    def test_join_does_not_draw_between_words_or_large_jumps(self):
        first = np.array([[0, 0], [1, 1], [1, 25], [2, 26]])
        second = np.array([[0, 0], [2, 1]])
        paths = list(join_words([("one", first), ("two", second)]))
        self.assertEqual([[[0, 0], [1, 1]], [[1, 25], [2, 26]], [[17, 0], [19, 1]]], [path.tolist() for path in paths])

    def test_brush_pen_lift_keeps_the_final_point(self):
        points = np.array([[10, 5, 0], [12, 6, 1], [20, 10, 1], [25, 15, 1]])
        paths = split_brush_strokes(points)
        self.assertEqual([[[0, 0], [6, 3]], [[30, 15]], [[45, 30]]], [path.tolist() for path in paths])

    def test_specialist_inputs_preserve_white_padding(self):
        config = {"image_height": 64, "max_width": 1024, "output_stride": 4, "preprocessing": {"scale": 1 / 255}}
        with tempfile.TemporaryDirectory() as directory:
            image = Path(directory) / "black.png"
            Image.new("RGB", (2, 5), "black").save(image)
            german = german_image_tensor(image, config)
            inria = inria_image_tensor(image)

        self.assertEqual((1, 1, 64, 28), german.shape)
        self.assertTrue(np.all(german[:, :, :, :26] == 0))
        self.assertTrue(np.all(german[:, :, :, 26:] == 1))
        self.assertEqual((1, 3, 96, 70), inria.shape)
        self.assertTrue(np.all(inria[:, :, :, 16:-16] == 1))
        self.assertTrue(np.all(inria[:, :, :, :16] == 0))
        self.assertTrue(np.all(inria[:, :, :, -16:] == 0))

    def test_german_input_preserves_proportions_at_the_width_limit(self):
        config = {"image_height": 64, "max_width": 100, "output_stride": 4, "preprocessing": {"scale": 1 / 255}}
        with tempfile.TemporaryDirectory() as directory:
            image = Path(directory) / "wide.png"
            Image.new("L", (100, 10), 0).save(image)
            german = german_image_tensor(image, config)

        self.assertEqual((1, 1, 64, 100), german.shape)
        self.assertTrue(np.all(german[:, :, :27, :] == 1))
        self.assertTrue(np.all(german[:, :, 27:37, :] == 0))
        self.assertTrue(np.all(german[:, :, 37:, :] == 1))
