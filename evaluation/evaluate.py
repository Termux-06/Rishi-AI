import argparse
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", default="datasets/processed/rishi_train.jsonl")
    args = parser.parse_args()
    path = Path(args.dataset)
    if not path.exists():
        raise SystemExit(f"Dataset not found: {path}")
    rows = [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]
    lengths = [len(row["text"]) for row in rows]
    scripts = {
        "latin": sum(any("a" <= ch.lower() <= "z" for ch in row["text"]) for row in rows),
        "tamil": sum(any("\u0b80" <= ch <= "\u0bff" for ch in row["text"]) for row in rows),
    }
    print(json.dumps({"records": len(rows), "mean_characters": round(sum(lengths) / len(rows), 2),
                      "latin_records": scripts["latin"], "tamil_records": scripts["tamil"]},
                     ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
