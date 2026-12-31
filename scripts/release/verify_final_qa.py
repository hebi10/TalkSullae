"""Require the security job and every device on an exact-source standalone QA run."""
import json
import os
import subprocess


REQUIRED = {
    "Build Android debug app and test runner",
    "Firestore security / transactional permission checks",
    "Validate manual full-QA source",
    "api29-phone · UI/IME/contrast captures",
    "api35-phone · UI/IME/contrast captures",
    "api36-phone · UI/IME/contrast captures",
    "api36-tablet · UI/IME/contrast captures",
}


def verify(source, api):
    result = api(f"actions/workflows/qa-2d.yml/runs?head_sha={source}"
                 "&branch=main&event=workflow_dispatch&per_page=100")
    runs = result["workflow_runs"]
    if not runs or len(runs) != result["total_count"]:
        raise RuntimeError("Incomplete standalone QA run history")
    run = max(runs, key=lambda r: (r["run_number"], r["run_attempt"]))
    if (run["head_sha"] != source or run["head_branch"] != "main" or
            run["event"] != "workflow_dispatch" or run["path"] != ".github/workflows/qa-2d.yml" or
            run["status"] != "completed" or run["conclusion"] != "success"):
        raise RuntimeError("Latest manual QA must pass on this exact main source")
    result = api(f"actions/runs/{run['id']}/jobs?per_page=100")
    if len(result["jobs"]) != result["total_count"]:
        raise RuntimeError("Incomplete device job list")
    for name in sorted(REQUIRED):
        matches = [job for job in result["jobs"] if job["name"] == name]
        if len(matches) != 1 or matches[0]["status"] != "completed" or matches[0]["conclusion"] != "success":
            raise RuntimeError(f"Required QA job unsuccessful: {name}")


if __name__ == "__main__":
    def api(path):
        return json.loads(subprocess.check_output(["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}"]))
    verify(os.environ["GITHUB_SHA"], api)
