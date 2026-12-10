"""Estimate the comment-free size of src/main/java against the Plugin Hub's review cap.

The Plugin Hub reviews plugins under 200k tokens of comment-stripped src/main code. The tokenizer isn't
available without third-party packages, so this counts characters and divides by a ratio measured on this
repo, rounded down so the estimate errs high. Re-measure it if the code's style changes a lot.

Two estimates are printed. Without leading indentation (3.77 characters per token) is the scale this repo's
size work has tracked: over the cap fails. With indentation (3.51) is the stricter reading: over the cap
only warns, since it isn't known that the hub counts indentation.

  python .github/scripts/check_source_size.py
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCE = ROOT / "src/main/java"
CHARS_PER_TOKEN = 3.77
INDENTED_CHARS_PER_TOKEN = 3.51
CAP_TOKENS = 200_000
# String and char literals are kept whole, so a "//" inside one isn't taken for a comment.
PARTS = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|/\*.*?\*/|//[^\n]*', re.S)


def lines(text):
    text = PARTS.sub(lambda m: m.group(0) if m.group(0)[0] in "\"'" else "", text)
    return [line.rstrip() for line in text.splitlines() if line.strip()]


def main():
    chars = indented = 0
    for path in sorted(SOURCE.rglob("*.java")):
        kept = lines(path.read_text(encoding="utf-8"))
        indented += len("\n".join(kept))
        chars += len("\n".join(line.lstrip() for line in kept))
    tokens = chars / CHARS_PER_TOKEN
    strict = indented / INDENTED_CHARS_PER_TOKEN
    print(f"src/main/java without comments: about {tokens:,.0f} of {CAP_TOKENS:,} tokens"
          f" ({strict:,.0f} counting indentation)")
    if tokens > CAP_TOKENS:
        print(f"::error::src/main/java is about {tokens:,.0f} tokens, over the Plugin Hub's {CAP_TOKENS:,}")
        sys.exit(1)
    if tokens > 0.9 * CAP_TOKENS:
        print(f"::warning::src/main/java is about {tokens:,.0f} tokens, within 10% of the Plugin Hub's {CAP_TOKENS:,}")
    elif strict > CAP_TOKENS:
        print(f"::warning::src/main/java is about {strict:,.0f} tokens if indentation counts,"
              f" over the Plugin Hub's {CAP_TOKENS:,}")


if __name__ == "__main__":
    main()
