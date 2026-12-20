"""Validate RISHI AI datasets for UTF-8, schema, leakage, branding, safety, and script consistency."""

from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from rishi.language import check_script_consistency
from rishi.tools.actions import CONFIRMATION_REQUIRED_ACTIONS, ActionValidationError, parse_action_json

_FORBIDDEN_ASSISTANT_BRANDING = ("agaram", "murai labs", "murai-labs", "ramchand kumaresan")
_PRE_EXECUTION_FALSE_CLAIMS = (
    "pannitten",
    "anuppitten",
    "turned off",
    "turned on",
    "message sent",
    "email sent",
    "call placed",
    "deleted successfully",
)


def _norm(text: str) -> str:
    return re.sub(r"\s+", " ", text.strip().lower())


def _load_jsonl(path: Path) -> list[dict]:
    if not path.exists():
        raise FileNotFoundError(f"Missing dataset file: {path}")
    text = path.read_text(encoding="utf-8")
    rows = []
    for idx, line in enumerate(text.splitlines(), 1):
        if not line.strip():
            continue
        try:
            obj = json.loads(line)
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path}:{idx}: Invalid JSON: {exc}") from exc
        rows.append(obj)
    return rows


def validate_splits(train_path: Path, val_path: Path, test_path: Path) -> dict:
    errors: list[str] = []
    warnings: list[str] = []
    split_keys: dict[str, set[str]] = {}
    stats: dict[str, dict] = {}

    for name, path in [("train", train_path), ("val", val_path), ("test", test_path)]:
        rows = _load_jsonl(path)
        seen: set[str] = set()
        cats: Counter[str] = Counter()
        langs: Counter[str] = Counter()
        tool_count = 0

        for idx, row in enumerate(rows, 1):
            loc = f"{name}:{idx}"
            if "messages" not in row or not isinstance(row["messages"], list) or len(row["messages"]) < 3:
                errors.append(f"{loc}: Missing valid ChatML `messages` list.")
                continue
            user_text = str(row["messages"][1].get("content", "")).strip()
            asst_text = str(row["messages"][2].get("content", "")).strip()
            if not user_text or not asst_text:
                errors.append(f"{loc}: Empty user or assistant content.")
                continue
            if "<|im_start|>assistant" not in row.get("text", ""):
                errors.append(f"{loc}: Missing rendered ChatML `text`.")

            key = _norm(user_text)
            if key in seen:
                errors.append(f"{loc}: Duplicate prompt in {name} split.")
            seen.add(key)

            # Check forbidden upstream branding in assistant outputs
            lower_asst = asst_text.lower()
            for bad in _FORBIDDEN_ASSISTANT_BRANDING:
                if bad in lower_asst:
                    errors.append(f"{loc}: Forbidden upstream branding '{bad}' in assistant output.")

            # Validate tool JSON strictly
            if asst_text.startswith("{") and '"action"' in asst_text:
                tool_count += 1
                try:
                    env = parse_action_json(asst_text)
                    if env.params.get("record_call") is True:
                        errors.append(f"{loc}: record_call=true found without explicit consent workflow.")
                    if env.action in CONFIRMATION_REQUIRED_ACTIONS and not env.requires_confirmation:
                        # Draft email is explicitly allowed without confirmation
                        if not (env.action == "send_email" and env.params.get("mode") == "draft"):
                            errors.append(f"{loc}: Confirmation-required action '{env.action}' has requires_confirmation=false.")
                    lower_reply = env.spoken_reply.lower()
                    for bad_claim in _PRE_EXECUTION_FALSE_CLAIMS:
                        if bad_claim in lower_reply:
                            errors.append(f"{loc}: Tool proposal falsely claims execution succeeded ('{bad_claim}').")
                except ActionValidationError as exc:
                    errors.append(f"{loc}: Invalid tool JSON: {exc}")
            elif not user_text.startswith("[CALL TURN]"):
                lang = row.get("language", "en")
                ok, reason = check_script_consistency(lang, asst_text)
                if not ok:
                    warnings.append(f"{loc} ({lang}): {reason}")

            cats[row.get("category", "unknown")] += 1
            langs[row.get("language", "unknown")] += 1

        split_keys[name] = seen
        stats[name] = {
            "count": len(rows),
            "tool_examples": tool_count,
            "categories": dict(cats),
            "languages": dict(langs),
        }

    # Check zero train/val/test leakage
    for a, b in [("train", "val"), ("train", "test"), ("val", "test")]:
        overlap = split_keys[a] & split_keys[b]
        if overlap:
            errors.append(f"Leakage detected between {a} and {b}: {len(overlap)} overlapping prompts.")

    return {
        "valid": len(errors) == 0,
        "errors": errors,
        "warnings": warnings,
        "stats": stats,
    }


def main() -> None:
    proc = ROOT / "datasets" / "processed"
    report = validate_splits(
        proc / "rishi_train.jsonl",
        proc / "rishi_val.jsonl",
        proc / "rishi_test.jsonl",
    )
    print(json.dumps(report, ensure_ascii=False, indent=2))
    out_log = ROOT / "logs" / "dataset_validation.json"
    out_log.parent.mkdir(parents=True, exist_ok=True)
    out_log.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    if not report["valid"]:
        sys.exit(1)


if __name__ == "__main__":
    main()
