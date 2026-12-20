$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot\..

if (-not (Test-Path ".venv\Scripts\python.exe")) {
    py -3.11 -m venv .venv
}

& .\.venv\Scripts\python.exe -m pip install --upgrade pip setuptools wheel
try {
    & .\.venv\Scripts\python.exe -m pip install torch torchvision torchaudio --index-url https://download.pytorch.org/whl/cu126
} catch {
    Write-Warning "CUDA PyTorch install failed; installing CPU build."
    & .\.venv\Scripts\python.exe -m pip install torch torchvision torchaudio
}
& .\.venv\Scripts\python.exe -m pip install -r requirements.txt

New-Item -ItemType Directory -Force models,datasets\raw,datasets\processed,tokenizer\models,training\finetune,training\scratch,inference,evaluation,configs,scripts,tests,logs,checkpoints | Out-Null
Write-Host "Setup complete. Activate with: .\.venv\Scripts\Activate.ps1"
