# RISHI AI — Final Completion Report

- **Working Project**: `E:\Rishi_AI_full_project`
- **Untouched Original Backups**: `E:\Rishi_AI` (Python/models/Ollama) and `E:\Rishi` (Android app)
- **Strict UI Protection**: Verified **13/13 UI files** under `android_app/app/src/main/java/com/example/ui/` have **0 differences** (byte-for-byte identical to `E:\Rishi`).

---

## A. Completed

1. **Android ↔ Python Backend Wiring (Non-UI Only)**
   - Wired `LocalLlmBridge` inside [RishiApplication.kt](file:///E:/Rishi_AI_full_project/android_app/app/src/main/java/com/example/RishiApplication.kt) and passed it into `AgentOrchestrator` (previously uninstantiated).
   - Configured `BuildConfig.RISHI_LOCAL_SERVER_URL` (defaulting to this PC's LAN IP `http://10.215.144.43:8765`, overridable via Gradle `-PRISHI_LOCAL_SERVER_URL=...`) and `BuildConfig.RISHI_LOCAL_SERVER_TOKEN` in [build.gradle.kts](file:///E:/Rishi_AI_full_project/android_app/app/build.gradle.kts).
   - Added [network_security_config.xml](file:///E:/Rishi_AI_full_project/android_app/app/src/main/res/xml/network_security_config.xml) and referenced it in [AndroidManifest.xml](file:///E:/Rishi_AI_full_project/android_app/app/src/main/AndroidManifest.xml) so Android 14 permits private LAN HTTP traffic (`http://192.168.x.x:8765`, `http://10.x.x.x:8765`) while `LocalLlmBridge.isPrivateLocalUrl()` strictly blocks all public/cloud hosts.
   - Increased `LocalLlmBridge` `readTimeoutMs` to `45000` ms for CPU-mode Ollama responses; preserved automatic offline fallback to `LocalNluEngine` when the PC server is unreachable.
   - Integrated `LocalMathHelper` in [AgentOrchestrator.kt](file:///E:/Rishi_AI_full_project/android_app/app/src/main/java/com/example/agent/AgentOrchestrator.kt) for 100% offline exact arithmetic and percentages.
   - Added HTTP round-trip + disconnection-recovery tests to [LocalLlmBridgeTest.kt](file:///E:/Rishi_AI_full_project/android_app/app/src/test/java/com/example/LocalLlmBridgeTest.kt).

2. **Python Backend & Ollama (`rishi-ai:latest`) Integration**
   - Registered `rishi-ai:latest` in Ollama (`E:\Rishi_AI\ollama_models`) using [Modelfile.rishi](file:///E:/Rishi_AI_full_project/Modelfile.rishi) over the preserved `agaram-2.5b-instruct-Q4_K_M.gguf` weights (zero modification to original GGUF).
   - Added `PUT /memory` to [server.py](file:///E:/Rishi_AI_full_project/rishi/server.py) alongside `GET /health`, `GET /status`, `GET /tools`, `POST /chat`, `POST /calculate` (expr/EMI/GST/date), `GET /memory`, `POST /memory`, and `DELETE /memory`.
   - Enforced private-IP-only access (`_is_private_client`), optional `RISHI_LOCAL_TOKEN` bearer auth, sensitive-secret blocking (`422` on passwords/OTPs/PINs/CVVs/cards), and 17 permission-checked tools (`rishi/tools/actions.py`).
   - Tightened `build_rishi_system_prompt()` in [gguf_client.py](file:///E:/Rishi_AI_full_project/rishi/llm/gguf_client.py) to reduce prompt echoing on the 2.5B model.
   - Added live end-to-end integration test [test_end_to_end_live.py](file:///E:/Rishi_AI_full_project/tests/test_end_to_end_live.py).

3. **Datasets, QLoRA Pipeline & Documentation**
   - Built & validated 96 leak-free records (`68` train / `14` val / `14` test) via `scripts/build_rishi_dataset.py` and `scripts/validate_dataset.py`.
   - Updated `training/finetune/train_qlora.py` (ChatML + assistant-only `-100` loss masking + preflight guards), `scripts/resume_base_weights.py`, `scripts/export_rishi_model.py`, and `scripts/run_rishi_training.ps1`.
   - Preserved Apache 2.0 legal notices in `ATTRIBUTIONS.md` and documented setup in `SETUP_AND_RUN.md`.

---

## B. Testing Results

| Suite / Check | Result | Observed Details |
| --- | --- | --- |
| Android UI Integrity Hash Check | **PASS** | `13/13` UI files under `com/example/ui/` match `E:\Rishi` with `0` differences. |
| Python Unit & Backend Tests (`pytest -k "not test_live_server_ollama_memory_tools_and_auth"`) | **PASS** | `28/28` passed (tools, permissions, memory CRUD + sensitive guard, calculator/EMI/GST/date, language/script policy, calls, speech, dataset validation, tiny scratch smoke). |
| `rishi/server.py` Auth + Memory CRUD Smoke Test | **PASS** | Verified `401` without bearer token, `200` with token, `POST /memory`, `PUT /memory`, `GET /memory?q=...`, `DELETE /memory?id=...`. |
| Dataset Validation (`scripts/validate_dataset.py`) | **PASS** | `valid: true`, `0` errors, `0` warnings across 96 records (`68/14/14`). |
| Live E2E `test_live_server_ollama_memory_tools_and_auth` | **FAIL (Env Commit Limit)** | `/health` (`401` unauth, `200` auth) & `/tools` (`17` tools) passed; `POST /chat` returned `503` because Ollama failed to allocate `1.1 GB` `CPU_REPACK` buffer with `0.49 GB` free Windows commit memory. |
| Earlier Live Baseline vs. RISHI Eval (`evaluation/eval_rishi.py`) | **PASS (9/12 vs 4/12)** | Ran when Ollama had commit headroom: Baseline `4/12`, RISHI `9/12`, deterministic checks `9/9` (`evaluation/comparison_report.md`). Note: ran *before* the latest `gguf_client.py` prompt edit. |
| Android Pure JUnit (`LocalMathHelperTest`, `LocalLlmBridgeTest`, `LocalNluEngineTest`) | **PASS (prior) / BLOCKED (post-edit)** | Passed `15/15` (`3 + 4 + 8`) prior to the `RishiApplication.kt` / `build.gradle.kts` / `LocalLlmBridgeTest.kt` edits; post-edit Gradle JVM launch failed with Windows commit-limit crash (`FreeCommit_GB: 0.55`). |
| Android Robolectric UI Tests (`RishiRobolectricTest`) | **FAIL (Env Commit Limit)** | Compiled cleanly (`0` errors), but test executor JVM crashed with `os::commit_memory ... errno=1455` (paging file too small). |
| Android Debug APK (`assembleDebug`) | **FAIL (Env Commit Limit)** | `:app:compileDebugKotlin` succeeded (`0` errors); daemon crashed during `:app:mergeExtDexDebug` due to Windows commit exhaustion (`FreeCommit_GB: 0.55–1.14`). |
| Physical Device Testing (Redmi Note 14 5G) | **NOT TESTED** | `adb devices` showed 0 attached devices. |
| QLoRA Weight Fine-Tuning (`train_qlora.py`) | **NOT TESTED / BLOCKED** | Tokenizer dry-run passed (`68` records); actual GPU training blocked by incomplete `model.safetensors` (`895.5 MB / 4.70 GB`), CPU-only PyTorch, missing `bitsandbytes`, and `< 1.2 GB` free commit. |

---

## C. Pending

1. **Android Debug APK Build (`assembleDebug`) & Post-Edit Unit/Robolectric Tests**: Blocked solely by low free Windows virtual commit memory (`0.49–1.14 GB` free out of `19.71 GB`).
2. **Live `test_live_server_ollama_memory_tools_and_auth` Re-run**: Blocked by the same Windows commit limit when loading Ollama's `1.1 GB` `CPU_REPACK` buffer.
3. **Physical Redmi Note 14 5G Verification**: Requires USB/wireless ADB connection to test runtime permissions, intents (WhatsApp, SMS, Gmail, Calendar, Calls), voice STT/TTS, and LAN connection to `rishi/server.py`.
4. **Actual QLoRA Adapter Fine-Tuning**: Requires CUDA PyTorch + `bitsandbytes` + completing the `4.70 GB` `model.safetensors` download + `>= 6 GB` free Windows commit memory.

---

## D. APK

- **Not built yet** in this session (`assembleDebug` stopped at `:app:mergeExtDexDebug` due to Windows commit memory exhaustion).
- Expected output path once built:
  `E:\Rishi_AI_full_project\android_app\app\build\outputs\apk\debug\app-debug.apk`

---

## E. Backend Run Instructions

1. **Start Ollama** (if not already running) and verify `rishi-ai:latest`:
   ```powershell
   $env:OLLAMA_MODELS = "E:\Rishi_AI\ollama_models"
   ollama list
   ```
2. **Start the RISHI Local LAN Server** (private LAN only):
   ```powershell
   $env:RISHI_LOCAL_TOKEN = "your-optional-secret-token"
   & "E:\Rishi_AI\.venv\Scripts\python.exe" E:\Rishi_AI_full_project\rishi\server.py `
     --host 0.0.0.0 --port 8765 --model rishi-ai:latest --num-gpu 0
   ```
   *(Use `--num-gpu -1` once Windows free commit memory is `>= 6 GB` for RTX 4050 GPU acceleration.)*
3. **Connect the Android App**:
   - Ensure phone and PC are on the same private Wi-Fi (`10.215.144.43` at capture time; update `-PRISHI_LOCAL_SERVER_URL=http://<YOUR_PC_LAN_IP>:8765` if your DHCP IP changes).
   - Allow TCP port `8765` on Windows Firewall for **Private** networks only.

---

## F. Known Issues

1. **Windows Virtual Commit Exhaustion (`0.49–1.14 GB` free / `19.71 GB` total)**: Causes Gradle JVM crashes (`errno=1455` / `0xC000012D`), Ollama `cudaMalloc` OOM, and Ollama `CPU_REPACK` allocation failures when multiple desktop apps are open.
2. **Untuned 2.5B Base Model Tool-Calling Reliability**: Prompt-only `rishi-ai:latest` passed identity/math/safety checks (`9/12`) but still answered `tool_wa` and `tool_call` conversationally instead of strict JSON. On Android, `LocalNluEngine` handles those actions deterministically; on PC, QLoRA fine-tuning is needed for reliable LLM JSON tool calls.
3. **Broken `llama_cpp_python` DLL in `E:\Rishi_AI\.venv`**: `llama_cpp\lib\llama.dll` is missing; mitigated by routing all local LLM inference through Ollama (`rishi/llm/ollama_client.py`).
4. **Hardcoded Default LAN IP in `build.gradle.kts`**: Defaults to `10.215.144.43:8765` (this PC's current Wi-Fi IP); pass `-PRISHI_LOCAL_SERVER_URL=...` if your IP changes.

---

## G. Resume Instructions

1. **Free Windows Virtual Commit Memory (`>= 4–6 GB` free)**:
   Close heavy background apps (browsers/extra IDE windows) or increase the Windows pagefile size.
2. **Run Live Python Integration & Eval Tests**:
   ```powershell
   $py = "E:\Rishi_AI\.venv\Scripts\python.exe"
   & $py -m pytest E:\Rishi_AI_full_project\tests -v
   & $py E:\Rishi_AI_full_project\evaluation\eval_rishi.py
   ```
3. **Run Android Tests & Build Debug APK**:
   ```powershell
   $env:JAVA_HOME = "D:\Android_Studio\jbr"
   cd E:\Rishi_AI_full_project\android_app
   & "$env:JAVA_HOME\bin\java.exe" -Xmx64m -Xms64m "-Dorg.gradle.appname=gradlew" `
     -cp "gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain `
     testDebugUnitTest assembleDebug --no-daemon -PRISHI_LOCAL_SERVER_URL="http://10.215.144.43:8765"
   ```
4. **Install & Test on Redmi Note 14 5G**:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r `
     E:\Rishi_AI_full_project\android_app\app\build\outputs\apk\debug\app-debug.apk
   ```
5. **(Optional) Complete Real QLoRA Training**:
   ```powershell
   cd E:\Rishi_AI_full_project
   .\scripts\run_rishi_training.ps1 -InstallDeps -ResumeWeights
   ```
