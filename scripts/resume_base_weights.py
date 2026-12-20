"""Resume downloading the compatible HuggingFace base weights (Apache-2.0) for QLoRA fine-tuning.

Preserves the existing partial download inside models/agaram-hf-instruct/.cache/huggingface/download/
so you do NOT re-download the ~895 MB already fetched.
"""

from __future__ import annotations

import argparse
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main() -> None:
    parser = argparse.ArgumentParser(description="Resume base safetensors download for RISHI QLoRA.")
    parser.add_argument("--repo-id", default="murai-labs/agaram-2.5b-instruct")
    parser.add_argument("--local-dir", default=str(ROOT / "models" / "agaram-hf-instruct"))
    args = parser.parse_args()

    from huggingface_hub import hf_hub_download

    target = Path(args.local_dir)
    target.mkdir(parents=True, exist_ok=True)
    print(f"Resuming model.safetensors from {args.repo_id} -> {target}")
    path = hf_hub_download(
        repo_id=args.repo_id,
        filename="model.safetensors",
        local_dir=str(target),
        resume_download=True,
    )
    print(f"Download complete: {path}")


if __name__ == "__main__":
    main()
