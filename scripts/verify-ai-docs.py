#!/usr/bin/env python3
"""校验 AI 约束文档与任务路由是否完整、一致。"""

from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ROUTING_FILE = ROOT / "docs" / "ai" / "task-routing.json"

REQUIRED_FILES = [
    "AGENTS.md",
    "CLAUDE.md",
    "CLAUDE-BACKEND.md",
    "CLAUDE-FRONTEND.md",
    "CLAUDE-AI.md",
    "CLAUDE-PROTOTYPE.md",
    "CLAUDE-REVIEW.md",
    "BREAKING-CHANGES.md",
    "CHANGELOG.md",
    "CONTRIBUTING.md",
    "SECURITY.md",
    "VERSION",
    "docs/architecture.md",
    "docs/versioning.md",
    "docs/contracts/README.md",
    "docs/ai/README.md",
    "docs/ai/runbook.md",
    "docs/ai/workspace-state.md",
    "docs/ai/onboarding.md",
    "docs/plans/README.md",
    "docs/prototype/README.md",
    "docs/templates/README.md",
    "docs/templates/PRD-TEMPLATE.md",
    "docs/templates/SPEC-TEMPLATE.md",
    "docs/templates/ADR-TEMPLATE.md",
    "docs/specs/ai-platform-v0.3.0.md",
    "docs/specs/ai-platform-v0.4.0.md",
    "docs/specs/ai-platform-v0.5.0.md",
]


def fail(message: str, errors: list[str]) -> None:
    errors.append(message)
    print(f"FAIL: {message}")


def main() -> int:
    errors: list[str] = []

    for path in REQUIRED_FILES:
        if not (ROOT / path).exists():
            fail(f"缺少文件: {path}", errors)

    if not ROUTING_FILE.exists():
        fail("缺少 docs/ai/task-routing.json", errors)
        return 1

    routing = json.loads(ROUTING_FILE.read_text(encoding="utf-8"))
    profiles = routing.get("profiles", {})
    if not profiles:
        fail("任务路由为空", errors)

    for name, profile in profiles.items():
        for item in profile.get("required", []):
            path = item if isinstance(item, str) else item.get("path")
            if not path:
                fail(f"任务 {name} 存在无效路由项", errors)
                continue
            if not (ROOT / path).exists():
                fail(f"任务 {name} 路由文件不存在: {path}", errors)

    version_file = ROOT / "VERSION"
    changelog = ROOT / "CHANGELOG.md"
    if version_file.exists() and changelog.exists():
        version = version_file.read_text(encoding="utf-8").strip()
        if not version:
            fail("VERSION 为空", errors)
        elif f"## [{version}]" not in changelog.read_text(encoding="utf-8"):
            fail(f"CHANGELOG 缺少版本条目: {version}", errors)

    if errors:
        print(f"\n共 {len(errors)} 个问题")
        return 1

    print(f"OK: {len(profiles)} 个任务路由，文档完整")
    return 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    raise SystemExit(main())
