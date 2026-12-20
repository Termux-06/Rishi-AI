import argparse
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", default="datasets/raw/rishi_identity.jsonl")
    parser.add_argument("--output", default="tokenizer/models/rishi_sp.model")
    parser.add_argument("--vocab-size", type=int, default=8000)
    args = parser.parse_args()
    try:
        import sentencepiece as spm
    except ImportError as exc:
        raise SystemExit("sentencepiece is required: pip install sentencepiece") from exc
    source = Path(args.input)
    corpus = source.with_suffix(".corpus.txt")
    import json
    with source.open("r", encoding="utf-8") as src, corpus.open("w", encoding="utf-8") as dst:
        for line in src:
            row = json.loads(line)
            dst.write(" ".join(str(row.get(k, "")) for k in ("instruction", "input", "output")) + "\n")
    Path(args.output).parent.mkdir(parents=True, exist_ok=True)
    spm.SentencePieceTrainer.train(
        input=str(corpus), model_prefix=str(Path(args.output).with_suffix("")),
        vocab_size=args.vocab_size, model_type="unigram",
        bos_id=1, eos_id=2, unk_id=0, pad_id=-1,
    )
    print("Saved", args.output)


if __name__ == "__main__":
    main()
