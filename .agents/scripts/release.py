import argparse
from datetime import date
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys


UNRELEASED_HEADER_RE = re.compile(r"^##\s+Unreleased\s*$", re.MULTILINE)
NEXT_VERSION_HEADER_RE = re.compile(r"^##\s+\S+", re.MULTILINE)
ADDED_SECTION_RE = re.compile(r"^###\s+Added\b", re.MULTILINE | re.IGNORECASE)
SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def parse_version_properties(path: Path) -> tuple[int, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    code = int(props.get("VERSION_CODE", "1"))
    name = props.get("VERSION_NAME", "1.0.0")
    return code, name


def write_version_properties(path: Path, code: int, name: str) -> None:
    path.write_text(f"VERSION_CODE={code}\nVERSION_NAME={name}\n", encoding="utf-8")


def extract_unreleased(changelog_text: str) -> tuple[str, str, str]:
    """Return (before_unreleased, unreleased_body, after_unreleased)."""
    m = UNRELEASED_HEADER_RE.search(changelog_text)
    if not m:
        raise ValueError("CHANGELOG.md does not contain a '## Unreleased' section.")

    header_end = m.end()
    rest = changelog_text[header_end:]
    next_m = NEXT_VERSION_HEADER_RE.search(rest)
    if next_m:
        unreleased_body = rest[: next_m.start()].strip()
        after_unreleased = rest[next_m.start() :].lstrip("\r\n")
    else:
        unreleased_body = rest.strip()
        after_unreleased = ""

    before_unreleased = changelog_text[: m.start()]
    return before_unreleased, unreleased_body, after_unreleased


def compute_next_version(current_name: str, unreleased_body: str) -> tuple[str, str]:
    m = SEMVER_RE.match(current_name.strip())
    if not m:
        raise ValueError(f"VERSION_NAME '{current_name}' is not valid MAJOR.MINOR.PATCH semver.")
    major, minor, patch = int(m.group(1)), int(m.group(2)), int(m.group(3))

    if ADDED_SECTION_RE.search(unreleased_body):
        return f"{major}.{minor + 1}.0", "minor"
    return f"{major}.{minor}.{patch + 1}", "patch"


def build_updated_changelog(
    before_unreleased: str,
    unreleased_body: str,
    after_unreleased: str,
    next_version: str,
    release_date: str,
) -> str:
    parts = [
        before_unreleased.rstrip("\r\n"),
        "## Unreleased",
        "",
        f"## {next_version} - {release_date}",
        "",
        unreleased_body,
    ]
    if after_unreleased:
        parts.extend(["", after_unreleased.rstrip("\r\n")])
    return "\n".join(line for line in parts if line is not None).lstrip("\n") + "\n"


def check_preflight(repo_root: Path, dry_run: bool = False) -> None:
    missing = []
    for rel in ("keystore.properties", "release-key.jks", "CHANGELOG.md", "version.properties"):
        if not (repo_root / rel).exists():
            missing.append(rel)
    if missing:
        raise FileNotFoundError(f"Missing required files: {', '.join(missing)}")

    if dry_run:
        return

    sa_file = repo_root / "firebase-service-account.json"
    cli_session = Path(os.environ.get("USERPROFILE", "")) / ".config" / "configstore" / "firebase-tools.json"
    try:
        has_cli_session = cli_session.exists()
    except PermissionError:
        has_cli_session = False

    if not sa_file.exists() and not has_cli_session:
        raise RuntimeError(
            "Firebase authentication not found. Provide firebase-service-account.json "
            "or authenticate via 'npx firebase-tools login'."
        )


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Finalize CHANGELOG.md, bump version, build signed APK, and publish to Firebase App Distribution."
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Show computed version bump and release notes without modifying files or running Gradle.",
    )
    parser.add_argument(
        "--skip-hosting",
        action="store_true",
        help="Skip publishing APK and version.json to Firebase Hosting.",
    )
    args = parser.parse_args()

    repo_root = Path(__file__).resolve().parents[2]
    check_preflight(repo_root, dry_run=args.dry_run)

    changelog_path = repo_root / "CHANGELOG.md"
    version_path = repo_root / "version.properties"

    original_changelog = changelog_path.read_text(encoding="utf-8")
    original_version_text = version_path.read_text(encoding="utf-8")

    before, unreleased_body, after = extract_unreleased(original_changelog)
    if not unreleased_body:
        print("ERROR: '## Unreleased' in CHANGELOG.md is empty. Add changes before releasing.", file=sys.stderr)
        return 1

    current_code, current_name = parse_version_properties(version_path)
    next_version, bump_type = compute_next_version(current_name, unreleased_body)
    release_date = date.today().isoformat()

    print(f"Current version : {current_name} (code {current_code})")
    print(f"Bump type       : {bump_type} (major unchanged)")
    print(f"Next version    : {next_version}")

    if args.dry_run:
        print("\n--- Release notes preview ---")
        print(unreleased_body)
        return 0

    updated_changelog = build_updated_changelog(
        before, unreleased_body, after, next_version, release_date
    )
    changelog_path.write_text(updated_changelog, encoding="utf-8")
    write_version_properties(version_path, current_code, next_version)

    gradlew = repo_root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    cmd = [
        str(gradlew),
        "testDebugUnitTest",
        "assembleRelease",
        "appDistributionUploadRelease",
    ]

    print(f"\nRunning: {' '.join(cmd)}")
    proc = subprocess.run(cmd, cwd=repo_root)
    if proc.returncode != 0:
        print("\nBuild/upload failed. Rolling back CHANGELOG.md and version.properties...", file=sys.stderr)
        changelog_path.write_text(original_changelog, encoding="utf-8")
        version_path.write_text(original_version_text, encoding="utf-8")
        return proc.returncode

    new_code, new_name = parse_version_properties(version_path)
    print(f"\nPublished v{new_name} (versionCode {new_code}) to Firebase App Distribution.")

    if not args.skip_hosting:
        apk_src = repo_root / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
        if not apk_src.exists():
            print(f"ERROR: Release APK not found at {apk_src}", file=sys.stderr)
            return 1

        tag_name = f"v{new_name}"
        apk_url = f"https://github.com/dened/app_lock/releases/download/{tag_name}/app-release.apk"

        gh_bin = shutil.which("gh")
        if gh_bin:
            gh_cmd = [
                gh_bin,
                "release",
                "create",
                tag_name,
                str(apk_src),
                "--title",
                tag_name,
                "--notes",
                unreleased_body,
            ]
            print(f"\nUploading APK to GitHub Releases: {' '.join(gh_cmd)}")
            gh_proc = subprocess.run(gh_cmd, cwd=repo_root)
            if gh_proc.returncode != 0:
                print("ERROR: GitHub Release creation failed.", file=sys.stderr)
                return gh_proc.returncode
        else:
            print(
                f"\nWARNING: 'gh' CLI not found. Upload {apk_src} manually to GitHub Release {tag_name} ({apk_url})."
            )

        version_json_path = repo_root / "web" / "version.json"
        version_payload = {
            "versionCode": new_code,
            "versionName": new_name,
            "apkUrl": apk_url,
            "releaseNotes": unreleased_body,
        }
        version_json_path.write_text(
            json.dumps(version_payload, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

        firebase_bin = shutil.which("firebase")
        if firebase_bin:
            deploy_cmd = [firebase_bin, "deploy", "--only", "hosting"]
        else:
            npx_bin = shutil.which("npx") or "npx"
            deploy_cmd = [npx_bin, "--yes", "firebase-tools", "deploy", "--only", "hosting"]

        deploy_env = os.environ.copy()
        sa_file = repo_root / "firebase-service-account.json"
        if sa_file.exists() and "GOOGLE_APPLICATION_CREDENTIALS" not in deploy_env:
            deploy_env["GOOGLE_APPLICATION_CREDENTIALS"] = str(sa_file)

        print(f"\nDeploying version.json to Firebase Hosting: {' '.join(deploy_cmd)}")
        hosting_proc = subprocess.run(deploy_cmd, cwd=repo_root, env=deploy_env)
        if hosting_proc.returncode != 0:
            print("WARNING: Firebase Hosting deploy failed.", file=sys.stderr)
            return hosting_proc.returncode
        print(f"Published v{new_name} (versionCode {new_code}) to Firebase Hosting.")

    subprocess.run(
        ["git", "add", "CHANGELOG.md", "version.properties", "web/version.json"],
        cwd=repo_root,
        check=False,
    )
    diff_cached = subprocess.run(["git", "diff", "--cached", "--quiet"], cwd=repo_root)
    if diff_cached.returncode != 0:
        subprocess.run(
            ["git", "commit", "-m", f"Release v{new_name} (code {new_code})"],
            cwd=repo_root,
            check=False,
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
