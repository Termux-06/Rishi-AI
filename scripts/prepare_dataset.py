import argparse
import json
import random
from pathlib import Path


def format_example(row):
    instruction = str(row.get("instruction", "")).strip()
    input_text = str(row.get("input", "")).strip()
    output = str(row.get("output", "")).strip()
    if not instruction or not output:
        raise ValueError("Each row needs instruction and output")
    prompt = f"### Instruction:\n{instruction}"
    if input_text:
        prompt += f"\n### Input:\n{input_text}"
    prompt += f"\n### Response:\n{output}"
    return prompt


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", nargs="+", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--val-output", default=None)
    parser.add_argument("--val-ratio", type=float, default=0.0)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    records = []
    seen = set()
    for src_arg in args.input:
        source = Path(src_arg)
        with source.open("r", encoding="utf-8") as src:
            for line_number, line in enumerate(src, 1):
                if not line.strip():
                    continue
                try:
                    row = json.loads(line)
                    text = format_example(row)
                except (json.JSONDecodeError, ValueError) as exc:
                    raise ValueError(f"{source}:{line_number}: {exc}") from exc
                if text not in seen:
                    seen.add(text)
                    records.append({"text": text})

    target = Path(args.output)
    target.parent.mkdir(parents=True, exist_ok=True)

    if args.val_output and args.val_ratio > 0 and len(records) > 1:
        rng = random.Random(args.seed)
        shuffled = list(records)
        rng.shuffle(shuffled)
        val_count = max(1, int(round(len(shuffled) * args.val_ratio)))
        val_records = shuffled[:val_count]
        train_records = shuffled[val_count:]
        val_target = Path(args.val_output)
        val_target.parent.mkdir(parents=True, exist_ok=True)
        with val_target.open("w", encoding="utf-8") as dst:
            for rec in val_records:
                dst.write(json.dumps(rec, ensure_ascii=False) + "\n")
        print(f"Wrote {len(val_records)} validation records to {val_target}")
    else:
        train_records = records

    with target.open("w", encoding="utf-8") as dst:
        for rec in train_records:
            dst.write(json.dumps(rec, ensure_ascii=False) + "\n")
    print(f"Wrote {len(train_records)} records to {target}")


if __name__ == "__main__":
    main()
