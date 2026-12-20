"""Deterministic, safe AST-based calculator, financial math, and date/time tools for RISHI AI."""

from __future__ import annotations

import ast
import math
import operator
import re
from datetime import date, datetime, timedelta, timezone
from typing import Any

# Safe operators only — NO eval(), NO attribute access, NO function calls outside whitelist
_BINARY_OPS: dict[type[ast.operator], Any] = {
    ast.Add: operator.add,
    ast.Sub: operator.sub,
    ast.Mult: operator.mul,
    ast.Div: operator.truediv,
    ast.FloorDiv: operator.floordiv,
    ast.Mod: operator.mod,
    ast.Pow: operator.pow,
}

_UNARY_OPS: dict[type[ast.unaryop], Any] = {
    ast.UAdd: operator.pos,
    ast.USub: operator.neg,
}

_SAFE_FUNCS: dict[str, Any] = {
    "sqrt": math.sqrt,
    "abs": abs,
    "round": round,
    "floor": math.floor,
    "ceil": math.ceil,
    "min": min,
    "max": max,
}

_MAX_EXPONENT = 1000


class CalculationError(ValueError):
    """Raised when an expression cannot be safely or validly evaluated."""


def _eval_node(node: ast.AST) -> float | int:
    if isinstance(node, ast.Expression):
        return _eval_node(node.body)
    if isinstance(node, ast.Constant):
        if isinstance(node.value, bool) or not isinstance(node.value, (int, float)):
            raise CalculationError("Only numeric constants are allowed.")
        return node.value
    if isinstance(node, ast.BinOp):
        op_type = type(node.op)
        if op_type not in _BINARY_OPS:
            raise CalculationError(f"Unsupported operator: {op_type.__name__}")
        left = _eval_node(node.left)
        right = _eval_node(node.right)
        if op_type is ast.Pow and abs(right) > _MAX_EXPONENT:
            raise CalculationError("Exponent magnitude too large.")
        if op_type in (ast.Div, ast.FloorDiv, ast.Mod) and right == 0:
            raise CalculationError("Division by zero.")
        return _BINARY_OPS[op_type](left, right)
    if isinstance(node, ast.UnaryOp):
        op_type = type(node.op)
        if op_type not in _UNARY_OPS:
            raise CalculationError(f"Unsupported unary operator: {op_type.__name__}")
        return _UNARY_OPS[op_type](_eval_node(node.operand))
    if isinstance(node, ast.Call):
        if not isinstance(node.func, ast.Name) or node.func.id not in _SAFE_FUNCS:
            raise CalculationError("Unsupported function call.")
        if node.keywords:
            raise CalculationError("Keyword arguments are not supported.")
        args = [_eval_node(arg) for arg in node.args]
        return _SAFE_FUNCS[node.func.id](*args)
    raise CalculationError(f"Disallowed expression element: {type(node).__name__}")


def _normalize_expression(expr: str) -> str:
    clean = expr.strip()
    clean = clean.replace("×", "*").replace("÷", "/").replace("−", "-").replace(",", "")
    # Convert "18% of 2500" -> "(18/100)*2500"
    clean = re.sub(
        r"(\d+(?:\.\d+)?)\s*%\s*(?:of)\s*(\d+(?:\.\d+)?)",
        r"((\1/100)*\2)",
        clean,
        flags=re.IGNORECASE,
    )
    # Convert "18% on 2500" / "2500 + 18%"
    clean = re.sub(
        r"(\d+(?:\.\d+)?)\s*([+\-])\s*(\d+(?:\.\d+)?)\s*%",
        r"(\1 \2 (\1 * \3 / 100))",
        clean,
    )
    # Convert standalone "X%" -> "(X/100)"
    clean = re.sub(r"(\d+(?:\.\d+)?)\s*%", r"(\1/100)", clean)
    return clean


def safe_calculate(expression: str) -> dict[str, Any]:
    """Safely evaluate an arithmetic or percentage expression without Python eval()."""
    if not expression or not expression.strip():
        raise CalculationError("Expression cannot be empty.")
    normalized = _normalize_expression(expression)
    if len(normalized) > 200:
        raise CalculationError("Expression is too long.")
    try:
        tree = ast.parse(normalized, mode="eval")
    except SyntaxError as exc:
        raise CalculationError(f"Invalid math syntax: {exc.msg}") from exc
    result = _eval_node(tree)
    if isinstance(result, float):
        rounded = int(result) if result.is_integer() and abs(result) < 1e15 else round(result, 6)
    else:
        rounded = result
    return {
        "expression": expression.strip(),
        "normalized": normalized,
        "result": rounded,
    }


def calculate_emi(principal: float, annual_rate_percent: float, months: int) -> dict[str, Any]:
    """Compute exact monthly loan EMI, total payable, and total interest."""
    if principal <= 0 or months <= 0 or annual_rate_percent < 0:
        raise CalculationError("Principal and months must be > 0, rate >= 0.")
    if annual_rate_percent == 0:
        emi = principal / months
    else:
        r = (annual_rate_percent / 100.0) / 12.0
        factor = (1 + r) ** months
        emi = principal * r * factor / (factor - 1)
    total_payment = emi * months
    total_interest = total_payment - principal
    return {
        "principal": round(principal, 2),
        "annual_rate_percent": round(annual_rate_percent, 4),
        "months": months,
        "monthly_emi": round(emi, 2),
        "total_payment": round(total_payment, 2),
        "total_interest": round(total_interest, 2),
    }


def calculate_gst(amount: float, gst_percent: float = 18.0, inclusive: bool = False) -> dict[str, Any]:
    """Compute GST breakdown (base amount, GST amount, total)."""
    if amount < 0 or gst_percent < 0:
        raise CalculationError("Amount and GST percentage must be non-negative.")
    if inclusive:
        base = amount / (1 + gst_percent / 100.0)
        gst_amt = amount - base
        total = amount
    else:
        base = amount
        gst_amt = amount * (gst_percent / 100.0)
        total = base + gst_amt
    return {
        "base_amount": round(base, 2),
        "gst_percent": round(gst_percent, 2),
        "gst_amount": round(gst_amt, 2),
        "total_amount": round(total, 2),
        "inclusive": inclusive,
    }


def date_calculate(
    operation: str = "add_days",
    base_date: str | None = None,
    target_date: str | None = None,
    days: int = 0,
    hours: int = 0,
    minutes: int = 0,
) -> dict[str, Any]:
    """Deterministic date/time offset and difference calculator."""
    now_local = datetime.now(timezone.utc).astimezone()

    def _parse_dt(value: str | None) -> datetime:
        if not value or value.lower() in {"today", "now"}:
            return now_local
        clean = value.strip()
        if clean.lower() == "tomorrow":
            return now_local + timedelta(days=1)
        if clean.lower() == "yesterday":
            return now_local - timedelta(days=1)
        if clean.endswith("Z"):
            clean = clean[:-1] + "+00:00"
        if len(clean) == 10 and clean[4] == "-" and clean[7] == "-":
            d = date.fromisoformat(clean)
            return datetime(d.year, d.month, d.day, tzinfo=now_local.tzinfo)
        dt = datetime.fromisoformat(clean)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=now_local.tzinfo)
        return dt

    base = _parse_dt(base_date)
    op = operation.lower().strip()

    if op == "add_days":
        out = base + timedelta(days=days, hours=hours, minutes=minutes)
        return {
            "operation": op,
            "base_date": base.date().isoformat(),
            "days_added": days,
            "result_date": out.date().isoformat(),
            "result_weekday": out.strftime("%A"),
            "result_iso": out.isoformat(timespec="seconds"),
        }
    if op == "diff_days":
        if not target_date:
            raise CalculationError("target_date is required for diff_days.")
        tgt = _parse_dt(target_date)
        delta_days = (tgt.date() - base.date()).days
        return {
            "operation": op,
            "base_date": base.date().isoformat(),
            "target_date": tgt.date().isoformat(),
            "difference_days": delta_days,
        }
    if op == "weekday":
        return {
            "operation": op,
            "date": base.date().isoformat(),
            "weekday": base.strftime("%A"),
        }
    if op == "current_time":
        return {
            "operation": op,
            "date": now_local.date().isoformat(),
            "time": now_local.strftime("%H:%M:%S"),
            "weekday": now_local.strftime("%A"),
            "iso": now_local.isoformat(timespec="seconds"),
        }
    raise CalculationError(f"Unsupported date_calc operation: {operation}")


# Lightweight detector for fast deterministic arithmetic routing from natural chat
_DIRECT_EXPR_RE = re.compile(
    r"^\s*(?:what\s+is|calculate|calc|compute|solve|eval)?\s*([\d\s+\-*/().,×÷%^]+(?:\s*%\s*of\s*[\d.,]+)?)\s*(?:\?|evvalavu|evlo|enna|=)?\s*$",
    re.IGNORECASE,
)


def try_extract_math_expression(text: str) -> str | None:
    """Extract a clean arithmetic expression if the message is a direct math query."""
    clean = text.strip()
    if not any(op in clean for op in ("+", "-", "*", "/", "×", "÷", "%")):
        return None
    # Skip phone numbers or dates like 2026-12-19 or +919876543210
    if re.search(r"\b\d{4}-\d{2}-\d{2}\b", clean):
        return None
    if re.fullmatch(r"\+?\d[\d\s-]{8,}", clean):
        return None
    pct_match = re.search(r"(\d+(?:\.\d+)?\s*%\s*of\s*[\d,]+(?:\.\d+)?)", clean, re.IGNORECASE)
    if pct_match:
        return pct_match.group(1)
    m = _DIRECT_EXPR_RE.match(clean)
    if m:
        candidate = m.group(1).strip()
        if sum(ch.isdigit() for ch in candidate) >= 2:
            return candidate
    return None
