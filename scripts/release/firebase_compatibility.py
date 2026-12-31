"""Bind the read-only Firebase inventory to explicitly reviewed device evidence."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

from check_firebase_callables import APP_CRITICAL_CALLABLES, unavailable_callables
from verify_aab import PROJECT, version_from_source


REPO = "hebi10/TalkSullae"
WORKFLOW = "ops09-firebase-readonly.yml"


def require(value, reason):
    if not value:
        raise RuntimeError(reason)


def revisions(report):
    require(report.get("project_id") == PROJECT and report.get("stage") == "OPS-09-readonly"
            and report.get("cloud_state_confirmed") is True
            and report.get("resource_inventory_matches_source") is True,
            "Unconfirmed Firebase inventory or project mismatch")
    revisions = report["observed"]["function_revisions"]
    require(set(APP_CRITICAL_CALLABLES) <= set(revisions), "Missing critical callable")
    versions = {}
    for name, item in sorted(revisions.items()):
        revision = item.get("revision")
        require(item.get("active") is True and isinstance(revision, str)
                and re.fullmatch(r"[a-z][a-z0-9-]{0,62}", revision), "Missing active revision: " + name)
        versions[name] = revision
    return hashlib.sha256(json.dumps(versions, sort_keys=True).encode()).hexdigest()


def validate(evidence, revision, code):
    allowed = {"revision_sha256", "previous_version_code", "invite", "join", "reconnect", "report_url"}
    require(isinstance(evidence, dict) and set(evidence) == allowed, "Missing reviewed client evidence")
    previous = evidence["previous_version_code"]
    require(type(previous) is int and 0 < previous < code, "An older installed client is required")
    require(evidence["revision_sha256"] == revision, "Reviewed server revisions changed")
    require(all(evidence[k] is True for k in ("invite", "join", "reconnect")),
            "Missing invitation, room join or reconnect proof")
    require(re.fullmatch(r"https://(?:drive\.google\.com/file/d/[A-Za-z0-9_-]+/view|"
                         r"docs\.google\.com/document/d/[A-Za-z0-9_-]+/edit|"
                         r"github\.com/hebi10/TalkSullae/actions/runs/[1-9][0-9]*)",
                         evidence["report_url"]), "Use a reviewed report link without query parameters")


def record(sha, code):
    path = Path("ops09-output/inventory.json")
    inventory = json.loads(path.read_text())
    revision = revisions(inventory)
    print("Deployed revision set SHA-256:", revision)
    inventory.update(source_sha=sha, candidate_version_code=code,
                     audit_run_id=int(os.environ["GITHUB_RUN_ID"]),
                     audit_attempt=int(os.environ["GITHUB_RUN_ATTEMPT"]))
    raw = os.environ.get("CLIENT_EVIDENCE", "").strip()
    if raw:
        evidence = json.loads(raw)
        validate(evidence, revision, code)
        inventory["reviewed_client_evidence"] = evidence
    path.write_text(json.dumps(inventory, indent=2) + "\n")


def evidence_run(run, sha):
    require(run.get("head_sha") == sha and run["head_branch"] == "main"
            and run["repository"]["full_name"] == REPO and run["head_repository"]["full_name"] == REPO
            and run["event"] == "workflow_dispatch" and run["path"] == ".github/workflows/" + WORKFLOW
            and run["status"] == "completed" and run["conclusion"] == "success",
            "Latest inventory must have succeeded on this exact main commit")


def check(inventory, sha, code, run, probe=unavailable_callables):
    evidence_run(run, sha)
    require(inventory["source_sha"] == sha and inventory["candidate_version_code"] == code
            and inventory["audit_run_id"] == run["id"] and inventory["audit_attempt"] == run["run_attempt"],
            "Stale inventory source, version or attempt")
    revision = revisions(inventory)
    proof = inventory.get("reviewed_client_evidence")
    validate(proof, revision, code)
    failures = probe()
    require(not failures, "Firebase routing failed: " + ", ".join(sorted(failures)))
    return (f"Firebase routing OK. Reviewed deployed revisions {revision}. "
            f"Older client {proof['previous_version_code']} invitation, join and reconnect "
            f"review: {proof['report_url']}. Inventory run {run['id']}, attempt {run['run_attempt']}.")


def verify(sha, code):
    def api(path):
        return json.loads(subprocess.check_output(["gh", "api", "repos/" + REPO + "/" + path]))
    require(os.environ["VERSION_CODE"] == str(code), "Release version does not match source")
    rows = api(f"actions/workflows/{WORKFLOW}/runs?event=workflow_dispatch&branch=main&head_sha={sha}&per_page=100")
    runs = rows["workflow_runs"]
    require(len(runs) == rows["total_count"] and runs, "Missing or incomplete inventory history")
    latest = max(runs, key=lambda r: (r["run_number"], r["run_attempt"]))
    evidence_run(latest, sha)
    with tempfile.TemporaryDirectory() as temp:
        subprocess.run(["gh", "run", "download", str(latest["id"]), "-R", REPO,
                        "-n", f"talksullae-firebase-ops09-readonly-{latest['run_attempt']}",
                        "-D", temp], check=True)
        report = Path(temp) / "inventory.json"
        require(report.is_file() and not report.is_symlink() and report.stat().st_size <= 262144,
                "Invalid inventory report")
        summary = check(json.loads(report.read_text()), sha, code, latest)
    require(api("git/ref/heads/main")["object"]["sha"] == sha, "main changed")
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as stream:
        print(summary, file=stream)


if __name__ == "__main__":
    require(os.environ["GITHUB_REPOSITORY"] == REPO and os.environ["GITHUB_REF"] == "refs/heads/main"
            and os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch", "Expected manual main workflow")
    code, _ = version_from_source("app/build.gradle.kts")
    {"record": record, "verify": verify}[sys.argv[1]](os.environ["GITHUB_SHA"], code)
