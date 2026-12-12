"""Verify a fresh main audit without creating a second Play edit or issuing credentials."""
import argparse
import hashlib
import json
import os
import re
import subprocess
import tempfile
import time
from datetime import datetime
from pathlib import Path

from play_closed import PACKAGE, PlaySafetyError, release_code, track_name

REPO = "hebi10/TalkSullae"
WORKFLOW = "play-internal.yml"
MAX_AGE_SECONDS = 3600


def trusted_run(run, sha, now):
    try:
        started = datetime.fromisoformat(run["run_started_at"].replace("Z", "+00:00")).timestamp()
        valid = (run["repository"]["full_name"] == REPO and
                 run["head_repository"]["full_name"] == REPO and
                 run["path"] == ".github/workflows/" + WORKFLOW and
                 run["event"] == "push" and run["head_branch"] == "main" and
                 re.fullmatch("[0-9a-f]{40}", sha) and run["head_sha"] == sha and
                 run["conclusion"] == "success" and 0 <= now - started <= MAX_AGE_SECONDS and
                 type(run["id"]) is int and run["id"] > 0)
    except (KeyError, ValueError, TypeError, AttributeError):
        valid = False
    if not valid:
        raise PlaySafetyError("Require a fresh successful same-SHA main push audit from play-internal.yml")
    return run["id"]


def verify(report, track, code):
    track = track_name(track)
    code = release_code(code)
    hashes = report.get("closed_track_hashes")
    current = report.get("current_max_code")
    if not (report.get("package") == PACKAGE and report.get("check") == "passed" and
            report.get("result") == "accepted_by_api" and report.get("api_committed") is False and
            isinstance(hashes, list) and hashlib.sha256(track.encode()).hexdigest() in hashes and
            type(current) is int and 0 <= current < code):
        raise PlaySafetyError("Cannot verify the existing closed track and a fresh versionCode")
    return {"package": PACKAGE, "current_max_code": current, "requested_version_code": code,
            "check": "passed", "api_committed": False, "closed_track_verified": True}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    sha = os.environ["GITHUB_SHA"]
    if (os.environ["GITHUB_REPOSITORY"] != REPO or os.environ["GITHUB_REF"] != "refs/heads/main"
            or not re.fullmatch("[0-9a-f]{40}", sha)):
        raise PlaySafetyError("Only the main repository can consume Play audit evidence")
    route = (f"repos/{REPO}/actions/workflows/{WORKFLOW}/runs?"
             f"branch=main&event=push&head_sha={sha}&per_page=1")
    runs = json.loads(subprocess.check_output(["gh", "api", route]))["workflow_runs"]
    if not runs:
        raise PlaySafetyError("No corresponding main push audit")
    run_id = trusted_run(runs[0], sha, time.time())
    with tempfile.TemporaryDirectory() as folder:
        subprocess.run(["gh", "run", "download", str(run_id), "--repo", REPO,
                        "--name", "talksullae-play-internal-readiness", "--dir", folder], check=True)
        artifact = Path(folder) / "play-internal-preflight.json"
        if artifact.is_symlink() or not artifact.is_file() or artifact.stat().st_size > 65536:
            raise PlaySafetyError("Missing or invalid signed-in Play API check")
        result = verify(json.loads(artifact.read_text(encoding="utf-8")),
                        os.environ["PLAY_CLOSED_TRACK"], args.version_code)
    result.update(source_sha=sha, audit_run_id=run_id)
    args.report.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
