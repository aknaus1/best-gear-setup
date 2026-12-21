"""Exercise source selection and the limit without downloading tokenizer data."""
import io
import pathlib
import tempfile
import unittest
from contextlib import redirect_stdout
from unittest.mock import Mock

from check_source_size import check, stripped


class SourceSizeTest(unittest.TestCase):
    def test_comments_and_indentation(self):
        text = "/* docs */\n\tint/**/n = 1; // note\n   \n\t/* more\n */    n++;"
        self.assertEqual("\tint n = 1;\n    n++;", stripped(text))

    def test_escaped_quotes_and_comment_markers_are_literal(self):
        text = r"""char c = '\''; String s = "\"// /* literal */";"""
        self.assertEqual(text, stripped(text + " /* ignored */"))

    def measure(self, first, second):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            for file in ("main/java/A.java", "main/java/app/B.java", "main/java/note.txt",
                         "main/resources/C.java", "test/java/D.java"):
                path = root / "src" / file
                path.parent.mkdir(exist_ok=True, parents=True)
                path.write_text("\tclass " + path.stem + " {} // ignored", encoding="utf-8")

            encodings = {"o200k_base": Mock(), "cl100k_base": Mock()}
            for name, count in zip(encodings, (first, second)):
                encodings[name].encode_ordinary.side_effect = [range(count - 1), range(1)]

            with redirect_stdout(io.StringIO()) as output:
                check(root, encodings.__getitem__)
            for encoding in encodings.values():
                calls = encoding.encode_ordinary.call_args_list
                self.assertEqual(["\tclass A {}", "\tclass B {}"], [call.args[0] for call in calls])
            return output.getvalue()

    def test_per_file_counts_below_limit(self):
        output = self.measure(179_999, 179_998)
        self.assertIn("o200k_base: 179,999", output)
        self.assertIn("cl100k_base: 179,998", output)
        self.assertIn("::warning::0 tokens available", output)

    def test_either_encoding_can_exceed_the_budget(self):
        for counts in [(180_000, 179_999), (179_999, 180_001)]:
            with self.subTest(counts=counts), self.assertRaisesRegex(SystemExit, "below 180,000"):
                self.measure(*counts)
