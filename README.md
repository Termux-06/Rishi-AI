# RISHI AI

RISHI AI is a local-first, open-source model development project for Tamil, English and Thanglish.
It supports QLoRA fine-tuning of licensed base models and from-scratch experiments on a small custom
Transformer.

> Hardware status: this project targets an RTX 4050 Laptop GPU (6 GB VRAM), but 1.5B-parameter
> scratch training is not expected to fit on this PC. Start with the 8M-25M toy experiments.

## Setup

```powershell
cd E:\Rishi_AI
.\scripts\setup.ps1
.\.venv\Scripts\Activate.ps1
python scripts\environment_probe.py
```

The setup script prefers a CUDA-enabled PyTorch build for Windows. Verify the base model license before
downloading and use only models whose license permits your intended fine-tuning and distribution.

## Dataset

Add JSONL records to `datasets/raw/rishi_identity.jsonl` (or replace it) with `instruction`, `input`,
and `output` fields, then run:

```powershell
python scripts\prepare_dataset.py --input datasets\raw\rishi_identity.jsonl --output datasets\processed\rishi_train.jsonl
```

The included identity dataset is seed content and should be expanded and reviewed before production use.

## Commands

```powershell
# Tiny from-scratch smoke run
python training\scratch\train_scratch.py --config configs\scratch_tiny.yaml --steps 20

# Fine-tune a licensed local or Hugging Face model
python training\finetune\train_qlora.py --config configs\finetune_4050.yaml

# Evaluate
python evaluation\evaluate.py --dataset datasets\processed\rishi_train.jsonl

# Greedy local inference
python inference\generate.py --checkpoint checkpoints\scratch_demo.pt --prompt "Who are you?"
```

`generate.py --base-model` can use Transformers for a fine-tuned checkpoint. Local/offline inference
requires model weights to be present locally.

## 6 GB VRAM guidance

- fine-tune 1B-1.5B in 4-bit only where bitsandbytes support is available; a 4050 6 GB can still need
  sequence length 256-512 and gradient checkpointing
- scratch experiments: 8M-25M parameters first, then 50M-100M only if measured memory allows
- do not attempt 1.5B scratch training until on a substantially larger GPU or with distributed/offload
- keep one training process, close other GPU applications, and monitor `nvidia-smi`

## Architecture

Optional/future modules are under `rishi/` and expose interfaces for speech, memory, tools and retrieval.
No paid API is required.
