import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

import torch
from rishi.tiny_model import TinyGPT


@torch.inference_mode()
def scratch_generate(checkpoint, prompt, max_new_tokens):
    state = torch.load(checkpoint, map_location="cpu", weights_only=False)
    cfg = state["config"]
    stoi = state["stoi"]
    itos = {i: ch for ch, i in stoi.items()}
    model = TinyGPT(state["vocab_size"], cfg["block_size"], cfg["n_layer"], cfg["n_head"], cfg["n_embd"])
    model.load_state_dict(state["model"])
    model.eval()
    ids = [stoi.get(ch, 0) for ch in prompt[-cfg["block_size"]:]]
    if not ids:
        ids = [0]
    for _ in range(max_new_tokens):
        context = torch.tensor(ids[-cfg["block_size"]:])[None]
        logits = model(context)[0, -1]
        next_id = int(torch.multinomial(torch.softmax(logits / 0.8, dim=-1), 1))
        ids.append(next_id)
    return prompt + "".join(itos.get(i, "<unk>") for i in ids[len(prompt):])


def hf_generate(model_path, prompt, max_new_tokens):
    from transformers import AutoModelForCausalLM, AutoTokenizer
    tokenizer = AutoTokenizer.from_pretrained(model_path, local_files_only=True)
    model = AutoModelForCausalLM.from_pretrained(model_path, local_files_only=True)
    inputs = tokenizer(prompt, return_tensors="pt")
    output = model.generate(**inputs, max_new_tokens=max_new_tokens, do_sample=True, temperature=0.8)
    print(tokenizer.decode(output[0], skip_special_tokens=True))


def gguf_generate(gguf_path, prompt, max_new_tokens, language="thanglish"):
    from rishi.llm import GGUFConfig, RishiGGUFClient, build_rishi_system_prompt

    client = RishiGGUFClient(GGUFConfig(model_path=gguf_path, max_tokens=max_new_tokens))
    reply = client.chat(
        [
            {"role": "system", "content": build_rishi_system_prompt(language=language)},
            {"role": "user", "content": prompt},
        ]
    )
    print(reply)


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", default="checkpoints/scratch_demo.pt")
    parser.add_argument("--base-model")
    parser.add_argument("--gguf", help="Path to a local GGUF model file.")
    parser.add_argument("--language", default="thanglish", choices=["en", "ta", "thanglish"])
    parser.add_argument("--prompt", default="Who are you?")
    parser.add_argument("--max-new-tokens", type=int, default=160)
    args = parser.parse_args()
    if args.gguf:
        gguf_generate(args.gguf, args.prompt, args.max_new_tokens, language=args.language)
    elif args.base_model:
        hf_generate(args.base_model, args.prompt, args.max_new_tokens)
    else:
        print(scratch_generate(Path(args.checkpoint), args.prompt, args.max_new_tokens))


if __name__ == "__main__":
    main()
