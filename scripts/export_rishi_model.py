"""Merge a trained RISHI LoRA adapter with the base weights and generate a deployable Modelfile."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main() -> None:
    parser = argparse.ArgumentParser(description="Export trained RISHI adapter to merged HF + Ollama Modelfile.")
    parser.add_argument("--base-model", default=str(ROOT / "models" / "agaram-hf-instruct"))
    parser.add_argument("--adapter-dir", default=str(ROOT / "checkpoints" / "rishi_adapter"))
    parser.add_argument("--merged-dir", default=str(ROOT / "models" / "rishi_model_merged"))
    parser.add_argument("--modelfile-out", default=str(ROOT / "Modelfile.rishi_finetuned"))
    args = parser.parse_args()

    adapter = Path(args.adapter_dir)
    if not (adapter / "adapter_config.json").exists():
        print(f"No trained LoRA adapter found at {adapter} (missing adapter_config.json).", file=sys.stderr)
        print("Run training first: python training/finetune/train_qlora.py --config configs/finetune_4050.yaml", file=sys.stderr)
        sys.exit(2)

    import torch
    from peft import PeftModel
    from transformers import AutoModelForCausalLM, AutoTokenizer

    merged_dir = Path(args.merged_dir)
    merged_dir.mkdir(parents=True, exist_ok=True)

    print(f"Loading base model: {args.base_model}")
    tokenizer = AutoTokenizer.from_pretrained(args.base_model, local_files_only=True)
    base = AutoModelForCausalLM.from_pretrained(
        args.base_model,
        torch_dtype=torch.bfloat16 if torch.cuda.is_available() and torch.cuda.is_bf16_supported() else torch.float16,
        device_map="cpu",
        local_files_only=True,
    )
    print(f"Merging adapter: {adapter}")
    model = PeftModel.from_pretrained(base, str(adapter))
    merged = model.merge_and_unload()
    merged.save_pretrained(str(merged_dir), safe_serialization=True)
    tokenizer.save_pretrained(str(merged_dir))
    print(f"Saved merged model -> {merged_dir}")

    gguf_target = ROOT / "models" / "rishi-2.5b-instruct-Q4_K_M.gguf"
    modelfile_text = (ROOT / "Modelfile.rishi").read_text(encoding="utf-8")
    modelfile_text = modelfile_text.replace(
        str(ROOT / "models" / "agaram-2.5b-instruct-Q4_K_M.gguf"),
        str(gguf_target),
    )
    Path(args.modelfile_out).write_text(modelfile_text, encoding="utf-8")
    print(f"Wrote Modelfile template -> {args.modelfile_out}")
    print("\nNext steps to convert merged weights -> GGUF -> Ollama:")
    print(f"  1. python llama.cpp/convert_hf_to_gguf.py {merged_dir} --outfile models/rishi-2.5b-f16.gguf --outtype f16")
    print(f"  2. llama.cpp/llama-quantize models/rishi-2.5b-f16.gguf {gguf_target} Q4_K_M")
    print(f"  3. ollama create rishi-ai-ft -f {args.modelfile_out}")


if __name__ == "__main__":
    main()
