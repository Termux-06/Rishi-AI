# Internal Attribution and License Notices

This file preserves required legal and technical attribution for third-party components used internally by the RISHI AI local workspace. User-facing application branding, prompts, and assistant responses use the **RISHI AI** identity exclusively and do not claim authorship of the underlying pretrained model architecture or base weights.

## Underlying Base Model Weights

- **Model**: `agaram-2.5b-instruct` / `agaram-2.5b-gguf` (`Q4_K_M`)
- **Copyright / Authors**: Copyright 2026 Murai Labs and Ramchand Kumaresan
- **Source**: https://huggingface.co/murai-labs/agaram-2.5b (and instruct/GGUF variants)
- **License**: Apache License, Version 2.0
- **Preserved Files**:
  - `models/agaram-hf-instruct/LICENSE`
  - `models/agaram-hf-instruct/NOTICE`
  - `models/agaram-2.5b-instruct-Q4_K_M.gguf` (original working quantized weights)
  - Untouched original backup at `E:\Rishi_AI` (SHA-256 recorded in `backups/original_model_manifest.txt`)

As required by Apache License 2.0 Section 4(d), redistribute the original `LICENSE` and `NOTICE` files with any redistributed model weights or derivative works.

## Upstream Pretraining Data Notices

Per the upstream `NOTICE` file, the pretrained base model's training corpus included third-party datasets with their own terms, including:
- `abhinand/tamil-alpaca` (GPL-3.0 card; upstream Stanford Alpaca CC BY-NC 4.0 research-only notice)
- `azharmo/tamil-orca` (Apache-2.0; synthetic outputs)
- OCR outputs from `bodhan-ai/indic-ocr` and Sarvam AI OCR API

Review those upstream terms before any commercial redistribution.

## Application & Libraries

- **Android App**: Kotlin, Jetpack Compose, Room, DataStore, AndroidX (Apache-2.0)
- **Python Backend & Training**: PyTorch, Transformers, PEFT, Accelerate, Datasets, Pydantic, PyYAML, SafeTensors, Ollama (local inference runtime)
