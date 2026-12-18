import json
import subprocess
import sys

REASON = (
    "Перед завершением задачи обнови CHANGELOG.md, так как репозиторий был изменён. "
    "Проверь изменения через git status / git diff, определи тип каждого изменения и добавь "
    "краткую запись (`- ...`) в раздел `## Unreleased` в соответствующий подраздел "
    "(создай подраздел в указанном порядке, если его ещё нет):\n"
    "- `### Added` — новая функциональность\n"
    "- `### Behaviour changes` — изменения поведения существующей логики\n"
    "- `### Changed` — рефакторинг, изменения конфигурации или существующих возможностей\n"
    "- `### Fixed` — исправления багов\n"
    "- `### Documentation` — документация и инструкции\n"
    "- `### Performance` — оптимизации производительности\n"
    "- `### Platforms` — изменения платформы, SDK, сборки или зависимостей\n"
    "До момента релиза все записи добавляются только в `## Unreleased`."
)


def allow_stop() -> None:
    print(json.dumps({"decision": "allow"}, ensure_ascii=False))


def main() -> None:
    try:
        payload = json.load(sys.stdin)
    except Exception:
        allow_stop()
        return

    if payload.get("continuationActive"):
        allow_stop()
        return

    if payload.get("terminationReason") != "NO_TOOL_CALL":
        allow_stop()
        return

    cwd = payload.get("cwd") or "."
    try:
        res = subprocess.run(
            ["git", "status", "--porcelain"],
            cwd=cwd,
            capture_output=True,
            text=True,
            timeout=5,
        )
        if res.returncode != 0:
            allow_stop()
            return
        lines = [line.strip() for line in res.stdout.splitlines() if line.strip()]
    except Exception:
        allow_stop()
        return

    if not lines:
        allow_stop()
        return

    changelog_updated = any(
        line.endswith("CHANGELOG.md") or "CHANGELOG.md" in line.split()
        for line in lines
    )
    if changelog_updated:
        allow_stop()
        return

    print(
        json.dumps(
            {
                "decision": "continue",
                "reason": REASON,
            },
            ensure_ascii=False,
        )
    )


if __name__ == "__main__":
    main()
