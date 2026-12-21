"""Estimate the Plugin Hub review size of production Java with indentation intact.

The Hub's exact counting method is not public. Keep both local counts below 170,000
to leave headroom under its 200,000-token automatic review threshold.
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[2]
LIMIT = 170_000
ENCODINGS = ("o200k_base", "cl100k_base")

# Match Java 11 strings and characters first so their comment markers survive.
PARTS = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*.*?\*/', re.S)


def stripped(text):
    def replace(match):
        part = match[0]
        if part[0] != "/":
            return part
        # Comments separate tokens. Keep the next line's indentation after a block comment.
        return "\n" if "\n" in part else " "

    code = PARTS.sub(replace, text)
    return "\n".join(line.rstrip() for line in code.splitlines() if line.strip())


def check(root, get_encoding):
    sources = {path.relative_to(root).as_posix(): stripped(path.read_text(encoding="utf-8"))
               for path in sorted((root / "src/main/java").rglob("*.java"))}
    if not sources:
        raise SystemExit("No Java files found under src/main/java")

    largest = 0
    for name in ENCODINGS:
        encoding = get_encoding(name)
        # Count each file separately. Treat special-token spellings in source as ordinary text.
        sizes = {path: len(encoding.encode_ordinary(code)) for path, code in sources.items()}
        total = sum(sizes.values())
        largest = max(largest, total)
        print(f"{name}: {total:,} tokens")
    print(f"Estimated review size with indentation: {largest:,} tokens (Hub threshold 200,000)")
    if largest >= LIMIT:
        raise SystemExit(f"::error::Reduce production Java by at least {largest - LIMIT + 1:,} tokens "
                         f"to stay below {LIMIT:,}.")
    remaining = LIMIT - 1 - largest
    warning = "::warning::" if largest > LIMIT - 5_000 else ""
    print(f"{warning}{remaining:,} tokens available below the {LIMIT:,} project limit.")


if __name__ == "__main__":
    try:
        import tiktoken
    except ImportError:
        raise SystemExit("Install the size checker dependency with "
                         "python -m pip install -r .github/scripts/requirements.txt")
    check(ROOT, tiktoken.get_encoding)
