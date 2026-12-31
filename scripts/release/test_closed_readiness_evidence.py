import hashlib
import unittest
from pathlib import Path

from play_closed import PlaySafetyError, PACKAGE
from play_internal import check_preflight
from verify_aab import version_from_source
from verify_closed_readiness import verify, trusted_run


class ClosedReadinessEvidenceTests(unittest.TestCase):
    sha = "e" * 40

    def setUp(self):
        class ReadOnly:
            def create_edit(self):
                return "edit"

            def list_tracks(self, edit):
                return [{"track": key} for key in ("internal", "alpha", "production")]

            def list_codes(self, edit, tracks):
                return {6, 9}

            def delete_edit(self, edit):
                self.deleted = True

        client = ReadOnly()
        self.report = dict(check_preflight(client, "auto"), result="accepted_by_api")
        self.assertTrue(client.deleted)
        self.run = dict(id=152, path=".github/workflows/play-internal.yml", head_branch="main",
                        head_sha=self.sha, event="push", conclusion="success",
                        repository={"full_name": "hebi10/TalkSullae"},
                        head_repository={"full_name": "hebi10/TalkSullae"},
                        run_started_at="2026-12-12T01:00:00Z")

    def test_same_main_read_only_check_verifies_existing_closed_track(self):
        self.assertEqual(trusted_run(self.run, self.sha, 1797038400), 152)
        self.assertEqual(self.report["closed_track_hashes"],
                         [hashlib.sha256(b"alpha").hexdigest()])
        result = verify(self.report, "alpha", 10)
        self.assertEqual(result["current_max_code"], 9)
        self.assertEqual(result["check"], "passed")
        self.assertFalse(result["api_committed"])

    def test_source_candidate_is_newer_than_internal_0_6_5(self):
        report = dict(self.report, current_max_code=12)
        code, _ = version_from_source(Path(__file__).resolve().parents[2] / "app/build.gradle.kts")
        with self.assertRaises(PlaySafetyError):
            verify(report, "alpha", 12)
        self.assertFalse(verify(report, "alpha", code)["api_committed"])
        with self.assertRaises(PlaySafetyError):
            verify(dict(report, current_max_code=code), "alpha", code)

    def test_wrong_or_old_run_is_rejected(self):
        for key, value in (("path", ".github/workflows/other.yml"),
                           ("head_sha", "a"*40), ("head_branch", "other"),
                           ("event", "pull_request"), ("conclusion", "failure"),
                           ("repository", {}), ("head_repository", {}),
                           ("run_started_at", "2026-12-10T01:00:00Z"),
                           ("run_started_at", "2026-12-13T01:00:00Z")):
            with self.subTest(key=key), self.assertRaises(PlaySafetyError):
                trusted_run(dict(self.run, **{key: value}), self.sha, 1797038400)

    def test_missing_track_forbidden_track_reused_code_and_wrong_app_fail(self):
        for track, code in (("absent", 10), ("production", 10), ("internal", 10),
                            ("alpha", 9), ("alpha", 8)):
            with self.subTest(track=track, code=code), self.assertRaises(PlaySafetyError):
                verify(self.report, track, code)
        for key, value in (("package", PACKAGE + ".test"), ("api_committed", True),
                           ("result", "failed"), ("check", "failed"), ("closed_track_hashes", []),
                           ("current_max_code", None), ("current_max_code", False)):
            with self.subTest(key=key), self.assertRaises(PlaySafetyError):
                verify(dict(self.report, **{key: value}), "alpha", 10)

    def test_2f_cannot_issue_deployment_credentials_or_publish(self):
        workflow = (Path(__file__).resolve().parents[2]/".github/workflows/play-preflight-2f.yml").read_text()
        self.assertIn("verify_closed_readiness.py", workflow)
        self.assertIn("lintRelease bundleRelease", workflow)
        self.assertIn("check_release_readiness.py", workflow)
        for command in ("id-token: write", "google-github-actions/auth", "play_closed.py deploy",
                        "continue-on-error:", "actions: write"):
            self.assertNotIn(command, workflow)
