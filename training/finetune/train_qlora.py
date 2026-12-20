"""Production QLoRA fine-tuning pipeline for RISHI AI on RTX 4050 (6 GB VRAM).

Features:
- ChatML formatting matching models/agaram-hf-instruct/chat_template.jinja
- Assistant-only loss masking (prompt & padding tokens masked to -100)
- 4-bit NF4 QLoRA via bitsandbytes + paged_adamw_8bit + gradient checkpointing
- Auto bfloat16/float16 selection for RTX 4050 Ada Lovelace
- Validation evaluation on rishi_val.jsonl + checkpoint saving & resume
- Reproducible seeding + structured JSON training log export
- Honest preflight checks: detects incomplete weights, CPU-only PyTorch, missing
  bitsandbytes, and low Windows commit memory BEFORE starting training.
"""

from __future__ import annotations

import argparse
import ctypes
import json
import os
import random
import sys
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

ASSISTANT_HEADER = "<|im_start|>assistant\n"
IM_END = "<|im_end|>"


def get_free_commit_gb() -> float | None:
    """Return available Windows virtual commit memory in GB (None on non-Windows)."""
    if sys.platform != "win32":
        return None
    try:
        class MEMORYSTATUSEX(ctypes.Structure):
            _fields_ = [
                ("dwLength", ctypes.c_ulong),
                ("dwMemoryLoad", ctypes.c_ulong),
                ("ullTotalPhys", ctypes.c_ulonglong),
                ("ullAvailPhys", ctypes.c_ulonglong),
                ("ullTotalPageFile", ctypes.c_ulonglong),
                ("ullAvailPageFile", ctypes.c_ulonglong),
                ("ullTotalVirtual", ctypes.c_ulonglong),
                ("ullAvailVirtual", ctypes.c_ulonglong),
                ("ullAvailExtendedVirtual", ctypes.c_ulonglong),
            ]

        stat = MEMORYSTATUSEX()
        stat.dwLength = ctypes.sizeof(MEMORYSTATUSEX)
        if ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(stat)):
            return round(stat.ullAvailPageFile / (1024**3), 2)
    except Exception:
        return None
    return None


def inspect_base_weights(base_model_dir: Path) -> dict[str, Any]:
    """Check whether HuggingFace safetensors weights are complete locally."""
    info: dict[str, Any] = {
        "path": str(base_model_dir),
        "exists": base_model_dir.exists(),
        "config_present": (base_model_dir / "config.json").exists(),
        "tokenizer_present": (base_model_dir / "tokenizer.json").exists(),
        "weights_complete": False,
        "partial_mb": 0.0,
    }
    single = base_model_dir / "model.safetensors"
    index = base_model_dir / "model.safetensors.index.json"
    if single.exists() and single.stat().st_size > 100 * 1024 * 1024:
        info["weights_complete"] = True
        info["weights_mb"] = round(single.stat().st_size / (1024**2), 2)
    elif index.exists():
        info["weights_complete"] = True
    else:
        dl_cache = base_model_dir / ".cache" / "huggingface" / "download"
        if dl_cache.exists():
            partials = list(dl_cache.glob("*.incomplete"))
            if partials:
                info["partial_mb"] = round(sum(p.stat().st_size for p in partials) / (1024**2), 2)
    return info


def run_preflight(cfg: dict[str, Any]) -> dict[str, Any]:
    """Run honest hardware, dependency, and model-weight readiness checks."""
    blockers: list[str] = []
    base_dir = ROOT / cfg["base_model"] if not Path(cfg["base_model"]).is_absolute() else Path(cfg["base_model"])
    weights = inspect_base_weights(base_dir)
    if not weights["weights_complete"]:
        if weights["partial_mb"] > 0:
            blockers.append(
                f"Base model weights incomplete ({weights['partial_mb']} MB partial download in cache; "
                "full model.safetensors is ~4.70 GB). Run: python scripts/resume_base_weights.py"
            )
        else:
            blockers.append(
                f"Base model safetensors missing in {base_dir}. Direct QLoRA fine-tuning from a Q4_K_M GGUF "
                "file is not supported. Run: python scripts/resume_base_weights.py"
            )

    cuda_available = False
    torch_version = "not installed"
    try:
        import torch

        torch_version = torch.__version__
        cuda_available = bool(torch.cuda.is_available())
        if not cuda_available:
            blockers.append(
                f"PyTorch ({torch_version}) has no CUDA support (torch.cuda.is_available() == False). "
                "Install CUDA wheel: pip install --upgrade torch --index-url https://download.pytorch.org/whl/cu126"
            )
    except ImportError:
        blockers.append("PyTorch is not installed.")

    bnb_available = False
    try:
        import bitsandbytes  # noqa: F401

        bnb_available = True
    except ImportError:
        blockers.append(
            "bitsandbytes is not installed (required for 4-bit NF4 QLoRA on 6 GB VRAM). "
            "Install: pip install bitsandbytes"
        )

    free_commit = get_free_commit_gb()
    min_commit = float(cfg.get("min_free_commit_gb", 4.5))
    if free_commit is not None and free_commit < min_commit:
        blockers.append(
            f"Low Windows virtual commit memory: {free_commit} GB free (need >= {min_commit} GB). "
            "Close heavy background apps or increase Windows pagefile size before GPU/QLoRA training."
        )

    return {
        "ready": len(blockers) == 0,
        "torch_version": torch_version,
        "cuda_available": cuda_available,
        "bitsandbytes_available": bnb_available,
        "free_commit_gb": free_commit,
        "weights": weights,
        "blockers": blockers,
    }


def build_chatml_prompt_and_response(row: dict[str, Any]) -> tuple[str, str]:
    """Split a dataset record into (prompt_including_assistant_header, assistant_response_with_end)."""
    messages = row.get("messages")
    if isinstance(messages, list) and len(messages) >= 3:
        parts = []
        for m in messages[:-1]:
            parts.append(f"<|im_start|>{m['role']}\n{m['content']}{IM_END}")
        prompt = "\n".join(parts) + f"\n{ASSISTANT_HEADER}"
        response = f"{messages[-1]['content']}{IM_END}\n"
        return prompt, response
    # Fallback for raw instruction/output rows
    text = str(row.get("text", ""))
    idx = text.rfind(ASSISTANT_HEADER)
    if idx != -1:
        return text[: idx + len(ASSISTANT_HEADER)], text[idx + len(ASSISTANT_HEADER) :]
    raise ValueError("Row lacks valid ChatML messages or <|im_start|>assistant marker.")


def tokenize_with_assistant_mask(
    tokenizer: Any,
    row: dict[str, Any],
    max_length: int,
    assistant_only_loss: bool = True,
) -> dict[str, list[int]]:
    """Tokenize one example with prompt tokens masked to -100 so loss trains assistant replies only."""
    prompt, response = build_chatml_prompt_and_response(row)
    prompt_ids = tokenizer(prompt, add_special_tokens=False)["input_ids"]
    resp_ids = tokenizer(response, add_special_tokens=False)["input_ids"]

    input_ids = (prompt_ids + resp_ids)[:max_length]
    attention_mask = [1] * len(input_ids)

    if assistant_only_loss:
        masked_len = min(len(prompt_ids), len(input_ids))
        labels = ([-100] * masked_len) + input_ids[masked_len:]
    else:
        labels = list(input_ids)

    return {
        "input_ids": input_ids,
        "attention_mask": attention_mask,
        "labels": labels,
    }


def load_jsonl(path: Path) -> list[dict[str, Any]]:
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]


def main() -> None:
    parser = argparse.ArgumentParser(description="RISHI AI QLoRA Trainer")
    parser.add_argument("--config", default=str(ROOT / "configs" / "finetune_4050.yaml"))
    parser.add_argument("--preflight-only", action="store_true", help="Only run readiness checks and exit.")
    parser.add_argument("--dry-run-tokenize", action="store_true", help="Verify ChatML tokenization & loss masking on CPU.")
    parser.add_argument("--resume-from-checkpoint", default=None, help="Resume training from a saved checkpoint dir.")
    args = parser.parse_args()

    import yaml

    cfg = yaml.safe_load(Path(args.config).read_text(encoding="utf-8"))

    if args.dry_run_tokenize:
        from transformers import AutoTokenizer

        base_dir = ROOT / cfg["base_model"] if not Path(cfg["base_model"]).is_absolute() else Path(cfg["base_model"])
        tok = AutoTokenizer.from_pretrained(str(base_dir), local_files_only=True)
        train_path = ROOT / cfg["train_dataset"]
        rows = load_jsonl(train_path)
        sample_stats = []
        skipped_empty_labels = 0
        for r in rows:
            out = tokenize_with_assistant_mask(
                tok, r, max_length=int(cfg["sequence_length"]), assistant_only_loss=bool(cfg["assistant_only_loss"])
            )
            trainable = sum(1 for x in out["labels"] if x != -100)
            if trainable == 0:
                skipped_empty_labels += 1
            sample_stats.append((len(out["input_ids"]), trainable))
        avg_len = round(sum(s[0] for s in sample_stats) / len(sample_stats), 1)
        avg_asst = round(sum(s[1] for s in sample_stats) / len(sample_stats), 1)
        max_len_seen = max(s[0] for s in sample_stats)
        print(
            json.dumps(
                {
                    "status": "tokenize_dry_run_ok",
                    "tokenizer": str(base_dir),
                    "records": len(rows),
                    "avg_total_tokens": avg_len,
                    "avg_assistant_trainable_tokens": avg_asst,
                    "max_tokens_seen": max_len_seen,
                    "truncated_or_empty_label_count": skipped_empty_labels,
                    "sequence_length_limit": cfg["sequence_length"],
                },
                indent=2,
            )
        )
        return

    preflight = run_preflight(cfg)
    print(json.dumps(preflight, indent=2))
    if args.preflight_only:
        sys.exit(0 if preflight["ready"] else 2)
    if not preflight["ready"]:
        print("\nTRAINING BLOCKED: resolve the preflight blockers listed above.", file=sys.stderr)
        sys.exit(2)

    # Full GPU QLoRA training path (only reached when all preflight checks pass)
    import torch
    from datasets import Dataset
    from peft import LoraConfig, get_peft_model, prepare_model_for_kbit_training
    from transformers import (
        AutoModelForCausalLM,
        AutoTokenizer,
        BitsAndBytesConfig,
        Trainer,
        TrainingArguments,
    )

    seed = int(cfg.get("seed", 42))
    random.seed(seed)
    torch.manual_seed(seed)
    torch.cuda.manual_seed_all(seed)

    base_dir = ROOT / cfg["base_model"] if not Path(cfg["base_model"]).is_absolute() else Path(cfg["base_model"])
    tokenizer = AutoTokenizer.from_pretrained(str(base_dir), local_files_only=True)
    if tokenizer.pad_token is None:
        tokenizer.pad_token = tokenizer.eos_token

    use_bf16 = torch.cuda.is_bf16_supported() if cfg.get("compute_dtype", "auto") == "auto" else cfg["compute_dtype"] == "bfloat16"
    compute_dtype = torch.bfloat16 if use_bf16 else torch.float16

    bnb_config = BitsAndBytesConfig(
        load_in_4bit=bool(cfg.get("load_in_4bit", True)),
        bnb_4bit_quant_type=cfg.get("bnb_4bit_quant_type", "nf4"),
        bnb_4bit_use_double_quant=bool(cfg.get("bnb_4bit_use_double_quant", True)),
        bnb_4bit_compute_dtype=compute_dtype,
    )

    model = AutoModelForCausalLM.from_pretrained(
        str(base_dir),
        quantization_config=bnb_config,
        device_map="auto",
        local_files_only=True,
    )
    model.config.use_cache = False
    model = prepare_model_for_kbit_training(model, use_gradient_checkpointing=bool(cfg.get("gradient_checkpointing", True)))

    lora_cfg = LoraConfig(
        r=int(cfg["lora_r"]),
        lora_alpha=int(cfg["lora_alpha"]),
        lora_dropout=float(cfg["lora_dropout"]),
        target_modules=list(cfg["target_modules"]),
        bias="none",
        task_type="CAUSAL_LM",
    )
    model = get_peft_model(model, lora_cfg)
    model.print_trainable_parameters()

    max_len = int(cfg["sequence_length"])
    asst_only = bool(cfg.get("assistant_only_loss", True))

    train_rows = [
        tokenize_with_assistant_mask(tokenizer, r, max_len, asst_only)
        for r in load_jsonl(ROOT / cfg["train_dataset"])
    ]
    val_rows = [
        tokenize_with_assistant_mask(tokenizer, r, max_len, asst_only)
        for r in load_jsonl(ROOT / cfg["val_dataset"])
    ]
    train_ds = Dataset.from_list(train_rows)
    val_ds = Dataset.from_list(val_rows)

    def data_collator(features: list[dict[str, Any]]) -> dict[str, torch.Tensor]:
        batch_max = max(len(f["input_ids"]) for f in features)
        pad_id = tokenizer.pad_token_id if tokenizer.pad_token_id is not None else 0
        input_ids, attn_mask, labels = [], [], []
        for f in features:
            pad_len = batch_max - len(f["input_ids"])
            input_ids.append(f["input_ids"] + [pad_id] * pad_len)
            attn_mask.append(f["attention_mask"] + [0] * pad_len)
            labels.append(f["labels"] + [-100] * pad_len)
        return {
            "input_ids": torch.tensor(input_ids, dtype=torch.long),
            "attention_mask": torch.tensor(attn_mask, dtype=torch.long),
            "labels": torch.tensor(labels, dtype=torch.long),
        }

    out_dir = ROOT / cfg["output_dir"]
    out_dir.mkdir(parents=True, exist_ok=True)
    training_args = TrainingArguments(
        output_dir=str(out_dir),
        num_train_epochs=float(cfg["epochs"]),
        per_device_train_batch_size=int(cfg["batch_size"]),
        per_device_eval_batch_size=1,
        gradient_accumulation_steps=int(cfg["gradient_accumulation"]),
        learning_rate=float(cfg["learning_rate"]),
        lr_scheduler_type=cfg.get("lr_scheduler_type", "cosine"),
        warmup_ratio=float(cfg.get("warmup_ratio", 0.05)),
        weight_decay=float(cfg.get("weight_decay", 0.01)),
        max_grad_norm=float(cfg.get("max_grad_norm", 1.0)),
        bf16=use_bf16,
        fp16=not use_bf16,
        optim=cfg.get("optim", "paged_adamw_8bit"),
        gradient_checkpointing=bool(cfg.get("gradient_checkpointing", True)),
        logging_steps=int(cfg.get("logging_steps", 2)),
        eval_strategy="steps",
        eval_steps=int(cfg.get("eval_steps", 10)),
        save_strategy="steps",
        save_steps=int(cfg.get("save_steps", 10)),
        save_total_limit=int(cfg.get("save_total_limit", 3)),
        load_best_model_at_end=True,
        metric_for_best_model="eval_loss",
        report_to="none",
        seed=seed,
    )

    trainer = Trainer(
        model=model,
        args=training_args,
        train_dataset=train_ds,
        eval_dataset=val_ds,
        data_collator=data_collator,
    )
    trainer.train(resume_from_checkpoint=args.resume_from_checkpoint)
    model.save_pretrained(str(out_dir))
    tokenizer.save_pretrained(str(out_dir))

    log_path = ROOT / cfg.get("log_file", "logs/rishi_training_log.json")
    log_path.parent.mkdir(parents=True, exist_ok=True)
    log_path.write_text(
        json.dumps(
            {
                "model_name": cfg.get("model_name", "rishi_model"),
                "adapter_name": cfg.get("adapter_name", "rishi_adapter"),
                "output_dir": str(out_dir),
                "compute_dtype": "bfloat16" if use_bf16 else "float16",
                "log_history": trainer.state.log_history,
            },
            indent=2,
        ),
        encoding="utf-8",
    )
    print(f"Saved RISHI LoRA adapter -> {out_dir}")
    print(f"Saved training log -> {log_path}")


if __name__ == "__main__":
    main()
