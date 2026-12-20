import json
import os
import subprocess
import sys
from pathlib import Path

import torch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from rishi.tiny_model import TinyGPT


def test_tiny_model_forward():
    model = TinyGPT(vocab_size=100, block_size=32, n_layer=2, n_head=4, n_embd=128)
    logits = model(torch.randint(0, 100, (2, 32)))
    assert logits.shape == (2, 32, 100)


def test_dataset_and_prepare():
    input_path = ROOT / "datasets/raw/rishi_identity.jsonl"
    output_path = ROOT / "datasets/processed/test_rishi.jsonl"
    output_path.parent.mkdir(parents=True, exist_ok=True)
    result = subprocess.run([sys.executable, str(ROOT / "scripts/prepare_dataset.py"),
                             "--input", str(input_path), "--output", str(output_path)],
                            cwd=ROOT, check=False, capture_output=True, text=True)
    assert result.returncode == 0, result.stderr
    rows = [json.loads(line) for line in output_path.read_text(encoding="utf-8").splitlines()]
    assert rows and "### Response:" in rows[0]["text"]
    output_path.unlink()


def test_scratch_smoke():
    env = os.environ.copy()
    env["OPENBLAS_NUM_THREADS"] = "1"
    env["OMP_NUM_THREADS"] = "1"
    result = subprocess.run([sys.executable, str(ROOT / "training/scratch/train_scratch.py"),
                             "--config", "configs/scratch_tiny.yaml", "--steps", "2"],
                            cwd=ROOT, env=env, check=False, capture_output=True, text=True)
    assert result.returncode == 0, result.stdout + result.stderr
    assert (ROOT / "checkpoints/scratch_demo.pt").exists()
