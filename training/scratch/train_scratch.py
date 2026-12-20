import argparse
import json
import random
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

import torch
import yaml
from torch.nn import functional as F
from rishi.tiny_model import TinyGPT


def load_config(path):
    with open(path, "r", encoding="utf-8") as f:
        return yaml.safe_load(f)


def dataset_tokens(dataset_path, vocab_size):
    if dataset_path.exists():
        text = dataset_path.read_text(encoding="utf-8")
    else:
        text = "RISHI AI Tamil English Thanglish local assistant identity " * 200
    chars = sorted(set(text))
    stoi = {ch: i + 1 for i, ch in enumerate(chars)}
    stoi["<unk>"] = 0
    ids = [stoi.get(ch, 0) for ch in text]
    if vocab_size < len(stoi):
        vocab_size = len(stoi)
    return ids, vocab_size, stoi


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", default="configs/scratch_tiny.yaml")
    parser.add_argument("--dataset", default="datasets/raw/rishi_identity.jsonl")
    parser.add_argument("--steps", type=int)
    args = parser.parse_args()
    cfg = load_config(args.config)
    torch.manual_seed(cfg["seed"])
    random.seed(cfg["seed"])
    device = "cuda" if cfg["device"] == "auto" and torch.cuda.is_available() else "cpu"
    if cfg["device"] != "auto":
        device = cfg["device"]
    ids, vocab_size, stoi = dataset_tokens(ROOT / args.dataset, cfg["vocab_size"])
    model = TinyGPT(vocab_size, cfg["block_size"], cfg["n_layer"], cfg["n_head"], cfg["n_embd"]).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=cfg["learning_rate"])
    block = cfg["block_size"]
    steps = args.steps or cfg["steps"]
    accumulation = cfg.get("gradient_accumulation", 1)
    scaler = torch.cuda.amp.GradScaler(enabled=(device == "cuda" and cfg.get("mixed_precision", False)))
    model.train()
    data = torch.tensor(ids, dtype=torch.long)
    for step in range(steps):
        if len(data) <= block + 1:
            raise RuntimeError("Dataset is too short")
        start = random.randrange(0, len(data) - block - 1)
        x = data[start:start + block][None].to(device)
        y = data[start + 1:start + block + 1][None].to(device)
        with torch.cuda.amp.autocast(enabled=(device == "cuda" and cfg.get("mixed_precision", False))):
            logits = model(x)
            loss = F.cross_entropy(logits.view(-1, vocab_size), y.view(-1)) / accumulation
        scaler.scale(loss).backward()
        if (step + 1) % accumulation == 0:
            scaler.step(optimizer)
            scaler.update()
            optimizer.zero_grad(set_to_none=True)
        if step % 10 == 0:
            print(f"step={step} loss={loss.item() * accumulation:.4f}")
    out = ROOT / cfg["checkpoint_dir"] / "scratch_demo.pt"
    out.parent.mkdir(parents=True, exist_ok=True)
    torch.save({"model": model.state_dict(), "vocab_size": vocab_size, "stoi": stoi,
                "config": cfg}, out)
    print(f"saved={out}")


if __name__ == "__main__":
    main()
