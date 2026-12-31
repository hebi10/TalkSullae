import unittest
from firebase_compatibility import PROJECT, REPO, WORKFLOW, APP_CRITICAL_CALLABLES, revisions, check
from verify_final_qa import REQUIRED, verify
from check_internal_readiness import audit
from check_release_readiness import audit as closed_audit


class ClientCompatibility(unittest.TestCase):
    def setUp(self):
        self.run_data = dict(id=19, run_attempt=2, path=".github/workflows/" + WORKFLOW,
                             head_sha="abc", head_branch="main", event="workflow_dispatch",
                             repository=dict(full_name=REPO), head_repository=dict(full_name=REPO),
                             status="completed", conclusion="success")
        self.inventory = dict(stage="OPS-09-readonly", project_id=PROJECT,
                              cloud_state_confirmed=True, resource_inventory_matches_source=True,
                              source_sha="abc", candidate_version_code=12, audit_run_id=19, audit_attempt=2,
                              observed={"function_revisions": {
                                  n: {"revision": "example-123", "active": True} for n in APP_CRITICAL_CALLABLES}})
        self.proof = dict(revision_sha256=revisions(self.inventory), previous_version_code=8,
                          invite=True, join=True, reconnect=True,
                          report_url="https://github.com/hebi10/TalkSullae/actions/runs/123")
        self.inventory["reviewed_client_evidence"] = self.proof

    def test_missing_or_incomplete_legacy_client_evidence(self):
        for proof in (None, {}, {**self.proof, "join": False}, {**self.proof, "reconnect": False},
                      {**self.proof, "previous_version_code": 12}, {**self.proof, "revision_sha256": "old"}):
            with self.subTest(proof=proof), self.assertRaises(RuntimeError):
                check({**self.inventory, "reviewed_client_evidence": proof}, "abc", 12, self.run_data,
                      lambda: self.fail("Invalid proof should not reach network"))

    def test_new_attempt_rejects_old_inventory(self):
        with self.assertRaises(RuntimeError):
            check(self.inventory, "abc", 12, {**self.run_data, "run_attempt": 3}, lambda: {})

    def test_missing_function_or_route(self):
        with self.assertRaisesRegex(RuntimeError, "requestJoin"):
            check(self.inventory, "abc", 12, self.run_data, lambda: {"requestJoin": "404"})
        self.inventory["observed"]["function_revisions"].pop("requestJoin")
        with self.assertRaisesRegex(RuntimeError, "Missing critical"):
            check(self.inventory, "abc", 12, self.run_data, lambda: {})

    def test_success_reports_server_identity(self):
        self.assertIn(self.proof["revision_sha256"], check(self.inventory, "abc", 12, self.run_data, lambda: {}))

    def test_same_sha_consumer_needs_no_signing_or_play_secrets(self):
        result = closed_audit({"PLAY_CLOSED_TRACK": "alpha"}, evidence_only=True)
        self.assertFalse(result["signing_checked"])
        self.assertFalse(result["play_api_access_verified"])
        self.assertTrue(result["track_name_format_valid"])

    def test_skipped_firebase_blocks_the_signer_even_with_a_green_workflow(self):
        run = {**self.run_data, "run_number": 10, "path": ".github/workflows/qa-2d.yml"}
        jobs = [dict(name=n, status="completed", conclusion="success") for n in REQUIRED]
        def api(path):
            if "/jobs?" in path:
                return {"total_count": len(jobs), "jobs": jobs}
            return {"total_count": 1, "workflow_runs": [run]}
        verify("abc", api)
        next(j for j in jobs if j["name"].startswith("Firestore"))["conclusion"] = "skipped"
        with self.assertRaisesRegex(RuntimeError, "Firestore"):
            verify("abc", api)

    def test_read_only_play_check_works_without_signing(self):
        result = audit({"PLAY_WORKLOAD_IDENTITY_PROVIDER": "example", "PLAY_SERVICE_ACCOUNT": "example"},
                       read_only=True)
        self.assertTrue(result["can_check_play_api"])
        self.assertFalse(result["signing_checked"])
        self.assertEqual(result["blocking_configuration"], [])
