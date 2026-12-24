"""Minimal YAML loader fallback used when PyYAML is unavailable."""

from __future__ import annotations

from typing import Any

try:
    import yaml  # type: ignore
except ImportError:  # pragma: no cover - optional when --no-sync-prowlarr is used
    yaml = None

def _strip_yaml_comment(line: str) -> str:
    in_single = False
    in_double = False
    escaped = False
    for i, ch in enumerate(line):
        if escaped:
            escaped = False
            continue
        if ch == "\\" and in_double:
            escaped = True
            continue
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == "#" and not in_single and not in_double:
            if i == 0 or line[i - 1].isspace():
                return line[:i].rstrip()
    return line.rstrip()


def _find_unquoted_colon(text: str) -> int:
    in_single = False
    in_double = False
    escaped = False
    for i, ch in enumerate(text):
        if escaped:
            escaped = False
            continue
        if ch == "\\" and in_double:
            escaped = True
            continue
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == ":" and not in_single and not in_double:
            if i + 1 == len(text) or text[i + 1].isspace():
                return i
    return -1


def _parse_yaml_scalar(val: str) -> Any:
    val = val.strip()
    if not val:
        return ""
    if (val.startswith('"') and val.endswith('"')) or (
        val.startswith("'") and val.endswith("'")
    ):
        inner = val[1:-1]
        if val.startswith('"'):
            inner = inner.replace('\\"', '"').replace("\\\\", "\\")
        return inner
    low = val.lower()
    if low == "true":
        return True
    if low == "false":
        return False
    if low in ("null", "~"):
        return None
    if val.isdigit() or (val.startswith("-") and val[1:].isdigit()):
        return int(val)
    return val


def _parse_yaml_block(
    lines: list[tuple[int, str]],
    idx: int,
    min_indent: int,
) -> tuple[Any, int]:
    if idx >= len(lines) or lines[idx][0] < min_indent:
        return None, idx
    base_indent, first_text = lines[idx]
    if first_text == "-" or first_text.startswith("- "):
        arr: list[Any] = []
        while (
            idx < len(lines)
            and lines[idx][0] == base_indent
            and (lines[idx][1] == "-" or lines[idx][1].startswith("- "))
        ):
            item_text = lines[idx][1][1:].strip()
            idx += 1
            if not item_text:
                val, idx = _parse_yaml_block(lines, idx, base_indent + 1)
                arr.append(val)
            elif (
                not item_text.startswith("{")
                and not item_text.startswith("[")
                and _find_unquoted_colon(item_text) != -1
            ):
                sub_lines: list[tuple[int, str]] = [(base_indent + 2, item_text)]
                while idx < len(lines) and lines[idx][0] > base_indent:
                    sub_lines.append(lines[idx])
                    idx += 1
                val, _ = _parse_yaml_block(sub_lines, 0, base_indent + 2)
                arr.append(val)
            else:
                arr.append(_parse_yaml_scalar(item_text))
                while idx < len(lines) and lines[idx][0] > base_indent:
                    idx += 1
        return arr, idx

    mapping: dict[str, Any] = {}
    while idx < len(lines) and lines[idx][0] >= base_indent:
        cur_indent, text = lines[idx]
        if cur_indent > base_indent:
            idx += 1
            continue
        if text == "-" or text.startswith("- "):
            break
        colon = _find_unquoted_colon(text)
        if colon == -1:
            idx += 1
            continue
        key = str(_parse_yaml_scalar(text[:colon]))
        val_part = text[colon + 1 :].strip()
        idx += 1
        if val_part:
            mapping[key] = _parse_yaml_scalar(val_part)
        else:
            if idx < len(lines) and (
                lines[idx][0] > cur_indent
                or (
                    lines[idx][0] == cur_indent
                    and (lines[idx][1] == "-" or lines[idx][1].startswith("- "))
                )
            ):
                child_indent = lines[idx][0]
                val, idx = _parse_yaml_block(lines, idx, child_indent)
                mapping[key] = val
            else:
                mapping[key] = None
    return mapping, idx


def load_yaml(yaml_text: str) -> Any:
    """Loads YAML using PyYAML if available, falling back to the built-in Cardigann YAML parser."""
    if yaml is not None:
        return yaml.safe_load(yaml_text)
    prepared: list[tuple[int, str]] = []
    for raw in yaml_text.splitlines():
        cleaned = _strip_yaml_comment(raw)
        if not cleaned.strip():
            continue
        indent = len(cleaned) - len(cleaned.lstrip(" "))
        prepared.append((indent, cleaned.strip()))
    if not prepared:
        return None
    res, _ = _parse_yaml_block(prepared, 0, prepared[0][0])
    return res


