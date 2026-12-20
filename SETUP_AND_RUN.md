# RISHI AI — Setup, Execution & Training Guide

Working project directory: `E:\Rishi_AI_full_project`
Untouched original backups: `E:\Rishi_AI` and `E:\Rishi`
Android app copy (UI unchanged): `E:\Rishi_AI_full_project\android_app`

---

## 1. Run RISHI AI Locally via Ollama (Windows PC)

Ollama reuses the existing local quantized model (`models/agaram-2.5b-instruct-Q4_K_M.gguf`) without modifying or deleting it.

```powershell
$env:OLLAMA_MODELS = "E:\Rishi_AI\ollama_models"
ollama create rishi-ai -f E:\Rishi_AI_full_project\Modelfile.rishi
ollama run rishi-ai
```

> **Note on GPU / Commit Memory**: On Windows 11 with 16 GB RAM, CUDA allocations reserve virtual commit memory. If free commit memory drops below ~2 GB, `Modelfile.rishi` defaults safely to `PARAMETER num_gpu 0` (CPU inference, ~18 tok/s). Once you close heavy apps or increase the Windows pagefile, set `num_gpu` to `-1` (or pass `--num-gpu -1` to `rishi/server.py`) for RTX 4050 GPU acceleration.

---

## 2. Run the RISHI Local LAN Server (for Redmi Note 14 5G)

Keep all data strictly inside your private Wi-Fi/LAN (never sends data to any cloud AI API):

```powershell
$env:RISHI_LOCAL_TOKEN = "change-this-to-your-secret-token" # Optional but recommended
& "E:\Rishi_AI\.venv\Scripts\python.exe" E:\Rishi_AI_full_project\rishi\server.py `
  --host 0.0.0.0 --port 8765 --model rishi-ai:latest --num-gpu 0
```

Endpoints:
- `GET /health` — Server and Ollama status
- `GET /status` — Model stats and memory count
- `POST /chat` — `{ "message": "...", "confirmed": false }`
- `POST /calculate` — Deterministic arithmetic, GST, EMI, and date calculations
- `GET /memory` | `GET /memory?q=...` | `POST /memory` | `DELETE /memory?id=N` | `DELETE /memory?scope=chat`
- `GET /tools` — Controlled tool registry & permission metadata

Connect from the Android app (`LocalLlmBridge`) using your PC's private LAN IP (e.g. `http://192.168.1.x:8765`). Public/cloud URLs are strictly blocked inside `LocalLlmBridge.kt`.

---

## 3. Run Interactive PC CLI Demo

```powershell
& "E:\Rishi_AI\.venv\Scripts\python.exe" E:\Rishi_AI_full_project\scripts\demo_rishi.py --language thanglish
```

---

## 4. Validate Datasets & Run Automated Tests

```powershell
$py = "E:\Rishi_AI\.venv\Scripts\python.exe"
& $py E:\Rishi_AI_full_project\scripts\build_rishi_dataset.py
& $py E:\Rishi_AI_full_project\scripts\validate_dataset.py
& $py -m pytest E:\Rishi_AI_full_project\tests -v
& $py E:\Rishi_AI_full_project\evaluation\eval_rishi.py
```

---

## 5. Resume & Run Real QLoRA Fine-Tuning (RTX 4050, 6 GB VRAM)

Direct fine-tuning from a `Q4_K_M` GGUF file is **not supported**. Use the compatible Apache-2.0 HuggingFace base weights (`models/agaram-hf-instruct`, where **895.50 MB** of the 4.70 GB `model.safetensors` is already cached):

1. Free virtual commit memory (>= 6 GB free): close Chrome/VS Code/extra Electron apps or increase Windows pagefile (System → About → Advanced system settings → Performance → Virtual memory).
2. Run the one-shot launcher with a fast internet connection:

```powershell
cd E:\Rishi_AI_full_project
.\scripts\run_rishi_training.ps1 -InstallDeps -ResumeWeights
```

3. Verify the trained adapter and export:

```powershell
& "E:\Rishi_AI\.venv\Scripts\python.exe" scripts\export_rishi_model.py
```

4. Convert the merged HuggingFace weights to GGUF (`llama.cpp/convert_hf_to_gguf.py` + `llama-quantize Q4_K_M`) and register with Ollama:

```powershell
ollama create rishi-ai-ft -f Modelfile.rishi_finetuned
```

---

## 6. Build / Test the Android App (UI Unchanged)

Open `E:\Rishi_AI_full_project\android_app` in Android Studio, **or** run unit tests from PowerShell using Android Studio's JBR:

```powershell
$env:JAVA_HOME = "D:\Android_Studio\jbr"
cd E:\Rishi_AI_full_project\android_app
& "$env:JAVA_HOME\bin\java.exe" -Xmx64m -Xms64m "-Dorg.gradle.appname=gradlew" `
  -cp "gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain testDebugUnitTest --no-daemon
```
