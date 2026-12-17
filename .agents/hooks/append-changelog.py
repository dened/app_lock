import argparse
import json
import os
from datetime import datetime, timezone


def get_last_change_id(path: str) -> int:
    if not os.path.exists(path):
        return 0
    with open(path, "rb") as f:
        f.seek(0, os.SEEK_END)
        pos = f.tell()
        if pos == 0:
            return 0
        # Read backwards only enough bytes to get the last non-empty line
        chunk_size = 4096
        buf = b""
        while pos > 0:
            read_size = min(chunk_size, pos)
            pos -= read_size
            f.seek(pos)
            buf = f.read(read_size) + buf
            lines = [ln for ln in buf.splitlines() if ln.strip() and not ln.lstrip().startswith(b"//")]
            if len(lines) >= 2 or (pos == 0 and lines):
                last_line = lines[-1].decode("utf-8", errors="ignore")
                try:
                    obj = json.loads(last_line)
                    if isinstance(obj.get("id"), int):
                        return obj["id"]
                except Exception:
                    pass
                break
    return 0


def main() -> None:
    parser = argparse.ArgumentParser(description="Append a flat change entry to CHANGELOG.jsonc")
    parser.add_argument("--file", default="CHANGELOG.jsonc", help="Path to CHANGELOG.jsonc")
    parser.add_argument("--title", required=True, help="Short title of the change")
    parser.add_argument("--user-request", required=True, help="Original user request/feedback")
    parser.add_argument("--changes", required=True, help="Summary of implemented changes")
    parser.add_argument("--conversation-id", default="", help="Optional conversation ID")
    args = parser.parse_args()

    next_id = get_last_change_id(args.file) + 1
    timestamp_utc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M")

    entry: dict = {
        "recordType": "change",
        "id": next_id,
        "timestampUtc": timestamp_utc,
    }
    if args.conversation_id:
        entry["conversationId"] = args.conversation_id
    entry["title"] = args.title
    entry["userRequest"] = args.user_request
    entry["changes"] = args.changes

    needs_newline = False
    if os.path.exists(args.file) and os.path.getsize(args.file) > 0:
        with open(args.file, "rb") as f:
            f.seek(-1, os.SEEK_END)
            needs_newline = f.read(1) != b"\n"

    with open(args.file, "a", encoding="utf-8") as f:
        if needs_newline:
            f.write("\n")
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")

    print(f"Appended change #{next_id} to {args.file}")


if __name__ == "__main__":
    main()
