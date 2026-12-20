import os
import platform
import sys


def main():
    print("Python:", sys.version.replace("\n", " "))
    print("Platform:", platform.platform())
    try:
        import torch
        print("PyTorch:", torch.__version__)
        print("Torch CUDA build:", torch.version.cuda)
        print("CUDA available:", torch.cuda.is_available())
        if torch.cuda.is_available():
            print("GPU:", torch.cuda.get_device_name(0))
            print("VRAM:", round(torch.cuda.get_device_properties(0).total_memory / 1024**3, 2), "GB")
    except Exception as exc:
        print("Torch probe failed:", repr(exc))


if __name__ == "__main__":
    main()
