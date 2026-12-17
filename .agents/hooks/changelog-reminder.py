import json
import subprocess
import sys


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
                "reason": (
                    "Перед завершением задачи кратко добавь в CHANGELOG.md "
                    "(в раздел хронологии и при необходимости в актуальную спецификацию), "
                    "что и почему было сделано."
                ),
            },
            ensure_ascii=False,
        )
    )


if __name__ == "__main__":
    main()
