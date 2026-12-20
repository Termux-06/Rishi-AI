"""Interactive PC CLI demo for RISHI AI (GGUF LLM + SQLite Memory + Speech + Autonomous Calls)."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.assistant import RishiAssistant
from rishi.calls import CallSessionConfig, SimulatedCallTransport


def main() -> None:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    parser = argparse.ArgumentParser(description="RISHI AI Interactive PC Demo")
    parser.add_argument("--gguf", default=str(ROOT / "models" / "agaram-2.5b-instruct-Q4_K_M.gguf"))
    parser.add_argument("--ollama-model", default="rishi-ai:latest")
    parser.add_argument("--use-gguf", action="store_true", help="Use llama-cpp-python GGUF instead of Ollama.")
    parser.add_argument("--db", default="data/rishi_demo.db")
    parser.add_argument("--language", default="thanglish", choices=["en", "ta", "thanglish"])
    parser.add_argument("--voice", default="female", choices=["male", "female", "custom"])
    parser.add_argument("--speak", action="store_true", help="Synthesize replies using RishiTTS.")
    args = parser.parse_args()

    transport = SimulatedCallTransport(
        remote_utterances=[
            "Hello, yaaru pesureenga?",
            "Okay sari, purinjidhu. Thanks!",
        ]
    )
    assistant = RishiAssistant(
        gguf_model_path=args.gguf,
        db_path=args.db,
        call_transport=transport,
        use_ollama=not args.use_gguf,
        ollama_model=args.ollama_model,
    )
    assistant.memory.set_preference("language", args.language)
    assistant.memory.set_preference("voice_profile", args.voice)

    print(f"RISHI AI ready (GGUF={args.gguf}, lang={args.language}, voice={args.voice})")
    print("Commands: /due (run due scheduled calls), /logs (call summaries), /screen <caller>, /exit\n")

    turn_idx = 0
    try:
        while True:
            try:
                user_text = input("You> ").strip()
            except (EOFError, KeyboardInterrupt):
                break
            if not user_text:
                continue
            if user_text.lower() in {"/exit", "exit", "quit"}:
                break

            if user_text.lower() == "/due":
                results = assistant.run_due_calls()
                if not results:
                    print("RISHI> No due scheduled calls right now.\n")
                for res in results:
                    print(f"RISHI [Call Summary]> {res.summary}")
                    print(f"Recording: {res.recording_path}\n")
                continue

            if user_text.lower() == "/logs":
                logs = assistant.memory.list_call_logs(limit=5)
                if not logs:
                    print("RISHI> No call logs yet.\n")
                for log in logs:
                    print(
                        f"[{log['created_at']}] ({log['direction']}) {log['contact_or_number']} "
                        f"-> {log['summary']} (audio: {log['recording_path']})"
                    )
                print()
                continue

            if user_text.lower().startswith("/screen "):
                caller = user_text[8:].strip() or "Unknown Caller"
                res = assistant.call_agent.run_call(
                    target=caller,
                    config=CallSessionConfig(
                        direction="inbound",
                        contact_or_number=caller,
                        objective="Screen incoming call",
                        language=args.language,
                        voice_profile=args.voice,
                    ),
                )
                print(f"RISHI [Screened Call]> {res.summary}\n{res.transcript}\n")
                continue

            turn_idx += 1
            audio_out = f"data/reply_{turn_idx}.mp3" if args.speak else None
            out = assistant.handle_user_message(
                user_text,
                confirmed=False,
                speak_output_path=audio_out,
            )
            print(f"RISHI> {out.reply_text}")
            if out.audio_path:
                print(f"  [TTS saved: {out.audio_path}]")

            if out.action_status == "confirmation_required" and out.action_envelope is not None:
                ans = input(f"Confirm {out.action_envelope.action}? [y/N]: ").strip().lower()
                if ans in {"y", "yes"}:
                    exec_out = assistant.registry.dispatch(out.action_envelope, confirmed=True)
                    print(f"  [Executed]: {exec_out}")
            print()
    finally:
        assistant.close()


if __name__ == "__main__":
    main()
