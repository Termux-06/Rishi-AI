# RISHI AI — Final Engineering & Status Report

- **Working project directory**: `E:\Rishi_AI_full_project`
- **Untouched original backups**:
  - PC / AI / Models / Ollama storage: `E:\Rishi_AI` (original GGUF SHA-256 recorded in `backups/original_model_manifest.txt`)
  - Original Android app: `E:\Rishi` (byte-for-byte untouched)
- **Android UI integrity**: Verified **13/13 UI files** in `E:\Rishi_AI_full_project\android_app\app\src\main\java\com\example\ui\` have **0 differences** compared to `E:\Rishi`.
- **Fine-tuning honesty**: **NO LoRA/model weights were trained in this session.** Exact blockers are documented under *Blocked by Technical Limitations*. No scratch toy model (`train_scratch.py`) was misrepresented as trained RISHI AI.

---

## 1. Completed

1. **Full safe backup & workspace isolation**
   - Copied `E:\Rishi_AI` (excluding `.venv`, caches) and `E:\Rishi` (into `android_app/`, excluding build artifacts) to `E:\Rishi_AI_full_project`.
   - Verified original and copied `agaram-2.5b-instruct-Q4_K_M.gguf` SHA-256 match identically.
   - Preserved Apache License 2.0 attribution (`LICENSE`, `NOTICE`, and `ATTRIBUTIONS.md`) while removing legacy branding from user-facing system prompts, Modelfiles, configs, and datasets.
2. **Local RISHI AI Ollama Model (`rishi-ai:latest`)**
   - Created `Modelfile.rishi` and `Modelfile` enforcing exclusive **RISHI AI** identity, Roman-only Thanglish replies, natural Tamil/English script matching, honest pre-execution reporting, and safe CPU default (`num_gpu 0`).
   - Registered `rishi-ai:latest` in Ollama reusing the existing GGUF layer (zero extra model disk usage).
3. **Curated, Leak-Free Datasets & Automated Validator**
   - Created `scripts/build_rishi_dataset.py` producing **96 unique curated records** (`datasets/raw/rishi_corpus_v2.jsonl`) split deterministically & stratified with zero leakage:
     - `datasets/processed/rishi_train.jsonl`: **68 records**
     - `datasets/processed/rishi_val.jsonl`: **14 records**
     - `datasets/processed/rishi_test.jsonl`: **14 records**
   - Covers Identity (EN/TA/Thanglish), natural Tamil/English/Roman-only Thanglish, assistant tasks, reasoning/math/date tool calls, memory CRUD, sensitive-data refusals, controlled Android actions (`record_call: false` by default, honest pre-execution wording), and autonomous call turns.
   - Created and ran `scripts/validate_dataset.py` (UTF-8, valid JSONL, ChatML structure, zero duplicates, zero split leakage, zero legacy branding in assistant outputs, zero unconsented `record_call: true`, zero fake pre-execution claims, strict Pydantic tool schema checks, Tamil/Thanglish script checks).
4. **Upgraded Local RISHI Backend (`rishi/`)**
   - `rishi/language.py`: Tamil / English / Thanglish detector and script consistency checker.
   - `rishi/tools/calculator.py`: Safe AST deterministic arithmetic (no `eval()`), percentages, EMI, GST, and date/time offset/diff/weekday engine.
   - `rishi/tools/actions.py`: Expanded controlled tool registry from 7 to **17 validated actions** (`calculate`, `date_calc`, `send_sms`, `calendar_create`, `set_reminder`, `memory_save`, `memory_search`, `memory_update`, `memory_delete`, `unsupported_action`), explicit permission metadata (`ACTION_PERMISSIONS`), confirmation gates, and consent-only `record_call: bool = False` default.
   - `rishi/memory/store.py`: Added `update_memory`, `delete_memory`, `list_memories`, `clear_chat_memories`, `wipe_all_memories`, `add_safe`, and `is_sensitive_text` guard blocking silently saving passwords, OTPs, PINs, CVVs, card numbers, and API keys.
   - `rishi/llm/ollama_client.py` & updated `rishi/llm/gguf_client.py`: Zero-dependency local Ollama HTTP client with automatic CPU fallback on CUDA OOM, plus strengthened RISHI system prompt.
   - `rishi/assistant.py`: Wired language detection, deterministic math fast-path, sensitive-memory guard, secret-recording refusal, memory CRUD, and local Ollama support.
   - `rishi/server.py`: Zero-dependency private-LAN-only HTTP server (`/health`, `/status`, `/chat`, `/calculate`, `/memory`, `/tools`) restricting access to loopback/RFC-1918 private IPs with optional `RISHI_LOCAL_TOKEN` bearer auth.
   - Fixed `scripts/demo_rishi.py` default model path and `rishi/calls/agent.py` default `record_call = False`.
   - Added `configs/rishi_config.yaml` and `SETUP_AND_RUN.md`.
5. **Fixed GPU-Ready QLoRA Training & Export Pipeline**
   - Rewrote `training/finetune/train_qlora.py` with ChatML formatting, **assistant-only loss masking (`-100`)**, 4-bit NF4 QLoRA (`bitsandbytes`), `paged_adamw_8bit`, gradient checkpointing, auto `bf16`/`fp16`, validation evaluation, checkpoint resume, JSON training log export, `--dry-run-tokenize`, and `--preflight-only`.
   - Updated `configs/finetune_4050.yaml` pointing to `models/agaram-hf-instruct`.
   - Added `scripts/resume_base_weights.py` (resumes the existing **895.50 MB** partial `model.safetensors` download), `scripts/export_rishi_model.py`, and `scripts/run_rishi_training.ps1`.
6. **Android App Integration (Zero UI Changes)**
   - Added `android_app/app/src/main/java/com/example/ai/LocalMathHelper.kt` (100% offline safe recursive-descent arithmetic & percentage evaluator).
   - Added `android_app/app/src/main/java/com/example/ai/LocalLlmBridge.kt` (privacy-locked LAN-only HTTP client strictly blocking all public/cloud hosts).
   - Integrated both into `android_app/app/src/main/java/com/example/agent/AgentOrchestrator.kt` with seamless fallback to on-device `LocalNluEngine`.
   - Added `LocalMathHelperTest.kt` and `LocalLlmBridgeTest.kt`.
7. **Evaluation Suite**
   - Created `evaluation/eval_rishi.py` comparing raw baseline GGUF vs. `rishi-ai:latest` + `RishiAssistant` orchestrator.
   - Saved `logs/eval_results.json` and `evaluation/comparison_report.md`.

---

## 2. Tested and Working

- **Dataset Validation (`scripts/validate_dataset.py`)**: **PASS** (`valid: true`, 0 errors, 0 warnings; 68 train / 14 val / 14 test).
- **QLoRA ChatML Tokenization & Masking Dry Run (`train_qlora.py --dry-run-tokenize`)**: **PASS** (68 records, avg 189.0 total tokens, avg 50.0 trainable assistant tokens, max 322 tokens < 512 limit, 0 truncated/empty labels).
- **Python Test Suite (`pytest tests -v`)**: **28/28 PASSED** (includes existing 22 tests updated for consent-only recording & 17-action schema, plus 6 new v2 tests).
- **Local LAN Server Smoke Test (`rishi/server.py`)**: **PASS** (`/health`, `/tools` [17 tools], `/calculate` [expr/EMI/GST], `/memory` [save + 422 sensitive block], `/chat` [exact math + sensitive refusal]).
- **Android Build & Kotlin Compilation (`compileDebugKotlin`, `compileDebugUnitTestKotlin`)**: **PASS** (0 errors using Android Studio JBR 25 + Gradle 9.3.1).
- **Android JUnit Unit Tests**: **15/15 PASSED** (0 failures, 0 errors):
  - `LocalLlmBridgeTest`: 3/3 PASSED
  - `LocalMathHelperTest`: 4/4 PASSED
  - `LocalNluEngineTest`: 8/8 PASSED
- **Live Ollama Baseline vs. RISHI Evaluation (`evaluation/eval_rishi.py`)**:
  - Raw Baseline (`hf.co/murai-labs/agaram-2.5b-gguf:Q4_K_M`): **4/12** passed (avg 2.35s CPU). Failed all 3 identity tests (claimed to be Agaram / Murai Labs), failed `18% of 2500` (`42 rupees`), failed password guard, failed both tool calls.
  - RISHI AI (`rishi-ai:latest` + `RishiAssistant`): **9/12** passed (avg 6.02s CPU; 0.00s for deterministic math & safety guards). Passed all 3 identity tests, Tamil & Thanglish script tests, both math tests (`450`, `7200`), both safety guards.
  - Deterministic Functional Checks: **9/9 PASSED**.
  - VRAM Snapshot: `659 MiB / 6141 MiB` before, `638 MiB / 6141 MiB` after (`num_gpu=0` CPU inference).

---

## 3. Implemented but Not Tested

- **Android Robolectric / Compose UI Tests (`RishiRobolectricTest`)**: Compiled with **0 errors**, but launching the Robolectric test executor JVM hit the Windows paging-file commit limit (`DOS error/errno=1455`). Re-run once free commit memory is >= 3 GB.
- **On-device APK installation on Redmi Note 14 5G**: Not installed or tested on physical phone hardware in this session.
- **Full GPU QLoRA Training & Adapter Export (`train_qlora.py`, `export_rishi_model.py`)**: Code implemented and tokenizer/preflight verified; actual GPU training & adapter merge have **not** executed yet.
- **Voice TTS/STT end-to-end audio tests**: Existing unit tests pass (`test_speech.py`), live microphone/audio playback not tested.

---

## 4. Blocked by Technical Limitations (Root Causes Measured)

1. **Direct GGUF fine-tuning unsupported**: The working local `agaram-2.5b-instruct-Q4_K_M.gguf` (1.49 GB) cannot be QLoRA fine-tuned directly; full `model.safetensors` weights are required.
2. **Incomplete base HuggingFace weights**: `models/agaram-hf-instruct` only has **895.50 MB** cached of the **5,051,544,800 byte (~4.70 GB)** `model.safetensors`. Measured HuggingFace download speed was **~0.37 MB/s** (~177 min ETA for the remaining ~3.83 GB).
3. **CPU-only PyTorch & missing `bitsandbytes`**: `E:\Rishi_AI\.venv` currently has `torch 2.12.0+cpu` (`torch.cuda.is_available() == False`) and no `bitsandbytes`.
4. **Tight Windows virtual commit memory**: Measured **0.22 GB – 1.11 GB free / 19.71 GB total**. This causes both Ollama CUDA allocation (`cudaMalloc` OOM despite ~5.5 GB free VRAM on RTX 4050) and the Robolectric JVM (`errno=1455`).
5. **Broken `llama_cpp_python` DLL in original `.venv`**: Missing `llama_cpp\lib\llama.dll` (worked around cleanly using the live local Ollama runtime via `rishi/llm/ollama_client.py`).
6. **Known prompt-only LLM gaps documented by evaluation (3/12 failed cases)**:
   - `tool_wa` and `tool_call`: Untuned `rishi-ai:latest` responded conversationally instead of emitting strict JSON tool calls (confirms why real QLoRA fine-tuning is still needed; on Android, `LocalNluEngine` already handles these deterministically).
   - `lang_en`: Stacked system prompts (`Modelfile.rishi` + `build_rishi_system_prompt`) caused the untuned 2.5B model to echo a Tamil translation of the system prompt at the end of its answer.

---

## 5. Requires Manual User Action

1. **Free Windows virtual commit memory (>= 6 GB free)** by closing heavy background apps (Chrome/extra IDE windows) and/or increasing the Windows pagefile size. This enables both RTX 4050 GPU inference (`num_gpu -1`) and Robolectric tests / QLoRA training.
2. **Finish downloading PyTorch CUDA + `bitsandbytes` + `model.safetensors`** on a faster connection and run actual QLoRA fine-tuning:
   ```powershell
   cd E:\Rishi_AI_full_project
   .\scripts\run_rishi_training.ps1 -InstallDeps -ResumeWeights
   ```
3. **Convert & test the fine-tuned adapter** (`scripts\export_rishi_model.py` + `llama.cpp` GGUF conversion + `ollama create rishi-ai-ft -f Modelfile.rishi_finetuned`), then re-run `evaluation\eval_rishi.py` comparing against baseline.
4. **Connect Redmi Note 14 5G**: Build/install `E:\Rishi_AI_full_project\android_app` via Android Studio on your phone (Android 14, 8 GB RAM). Keep `LocalNluEngine` for 100% offline phone actions and optionally point `LocalLlmBridge` to your PC's private LAN IP running `rishi\server.py`.
5. **Expand dataset with native Tamil review**: The 96 curated examples are clean, leak-free, and schema-verified — expand with reviewed Tamil/Thanglish multi-turn conversations before final production training.
