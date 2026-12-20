# RISHI AI - End-to-End QLoRA Training Launcher (Windows PowerShell)
param(
    [string]$Config = "configs\finetune_4050.yaml",
    [switch]$InstallDeps,
    [switch]$ResumeWeights
)

$ErrorActionPreference = "Stop"
$Py = "E:\Rishi_AI\.venv\Scripts\python.exe"
if (-not (Test-Path $Py)) { $Py = "python" }

Set-Location "E:\Rishi_AI_full_project"

if ($InstallDeps) {
    Write-Host "Installing CUDA-enabled PyTorch (cu126) and bitsandbytes..." -ForegroundColor Cyan
    & $Py -m pip install --upgrade torch torchvision torchaudio --index-url https://download.pytorch.org/whl/cu126
    & $Py -m pip install --upgrade bitsandbytes accelerate peft transformers datasets pyyaml pydantic
}

if ($ResumeWeights) {
    Write-Host "Resuming base safetensors download..." -ForegroundColor Cyan
    & $Py scripts\resume_base_weights.py
}

Write-Host "1/3 Validating datasets..." -ForegroundColor Cyan
& $Py scripts\validate_dataset.py

Write-Host "2/3 Running QLoRA preflight check..." -ForegroundColor Cyan
& $Py training\finetune\train_qlora.py --config $Config --preflight-only
if ($LASTEXITCODE -ne 0) {
    Write-Host "Preflight blocked training. Fix the blockers listed above and re-run." -ForegroundColor Yellow
    exit $LASTEXITCODE
}

Write-Host "3/3 Launching RISHI QLoRA fine-tuning..." -ForegroundColor Green
& $Py training\finetune\train_qlora.py --config $Config
