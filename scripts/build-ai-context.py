#!/usr/bin/env python3
"""按任务类型生成 AI 上下文包。

用法：
    python scripts/build-ai-context.py --list-tasks
    python scripts/build-ai-context.py --task framework-backend
    python scripts/build-ai-context.py --task release --output .ai-context/release.md
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ROUTING_FILE = ROOT / "docs" / "ai" / "task-routing.json"


def load_routing() -> dict:
    if not ROUTING_FILE.exists():
        raise SystemExit(f"缺少任务路由文件: {ROUTING_FILE}")
    return json.loads(ROUTING_FILE.read_text(encoding="utf-8"))


def required_entries(profile: dict) -> list[tuple[str, list[str] | None]]:
    entries: list[tuple[str, list[str] | None]] = []
    for item in profile.get("required", []):
        if isinstance(item, str):
            entries.append((item, None))
        elif isinstance(item, dict):
            entries.append((item["path"], item.get("sections")))
        else:
            raise SystemExit(f"无法识别的路由项: {item!r}")
    return entries


def extract_section(text: str, section: str) -> str:
    """按 Markdown 标题提取章节，标题必须完全匹配。"""
    lines = text.splitlines()
    start = None
    level = None
    for index, line in enumerate(lines):
        stripped = line.strip()
        if not stripped.startswith("#"):
            continue
        heading = stripped.lstrip("#").strip()
        if heading == section:
            start = index
            level = len(stripped) - len(stripped.lstrip("#"))
            break
    if start is None:
        raise SystemExit(f"找不到章节: {section}")

    end = len(lines)
    for index in range(start + 1, len(lines)):
        stripped = lines[index].strip()
        if not stripped.startswith("#"):
            continue
        current_level = len(stripped) - len(stripped.lstrip("#"))
        if current_level <= level:
            end = index
            break
    return "\n".join(lines[start:end]).rstrip() + "\n"


def build_context(task: str) -> str:
    routing = load_routing()
    profiles = routing.get("profiles", {})
    if task not in profiles:
        raise SystemExit(f"未知任务类型: {task}；可用: {', '.join(sorted(profiles))}")

    profile = profiles[task]
    parts = [
        f"# AI 上下文包: {task}",
        "",
        f"摘要：{profile.get('summary', '')}",
        "",
    ]

    for path, sections in required_entries(profile):
        file_path = ROOT / path
        if not file_path.exists():
            raise SystemExit(f"路由文件不存在: {path}")
        text = file_path.read_text(encoding="utf-8")
        if sections:
            for section in sections:
                parts.extend([f"## 来源: {path} / {section}", "", extract_section(text, section), ""])
        else:
            parts.extend([f"## 来源: {path}", "", text.rstrip(), ""])

    verify = profile.get("verify") or []
    if verify:
        parts.extend(["## 验证清单", ""])
        parts.extend(f"- [ ] {item}" for item in verify)
        parts.append("")

    return "\n".join(parts)


def main() -> int:
    parser = argparse.ArgumentParser(description="生成 AI 任务上下文")
    parser.add_argument("--task", help="任务类型")
    parser.add_argument("--list-tasks", action="store_true", help="列出任务类型")
    parser.add_argument("--output", help="输出文件；不传则打印到标准输出")
    args = parser.parse_args()

    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    if args.list_tasks:
        profiles = load_routing().get("profiles", {})
        for name, profile in profiles.items():
            print(f"{name}\t{profile.get('summary', '')}")
        return 0

    if not args.task:
        parser.error("必须指定 --task 或 --list-tasks")

    context = build_context(args.task)
    if args.output:
        output = ROOT / args.output
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(context, encoding="utf-8")
        print(f"已生成: {output}")
    else:
        print(context)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
