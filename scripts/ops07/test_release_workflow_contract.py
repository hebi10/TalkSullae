"""Offline regression guards for the TalkSullae GalliPick-style release pipeline."""
import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WF = ROOT / ".github" / "workflows"


def workflow(name):
    return (WF / name).read_text(encoding="utf-8")


class ReleaseWorkflowContractTests(unittest.TestCase):
    def test_full_device_matrix_runs_on_main_and_feature_pr(self):
        qa = workflow("qa-2d.yml")
        self.assertIn("  push:\n    branches: [main]", qa)
        self.assertIn("  pull_request:", qa)
        self.assertIn("  workflow_call:", qa)
        for label in ("api29-phone", "api35-phone", "api36-phone", "api36-tablet"):
            with self.subTest(label=label):
                self.assertIn(label, qa)
        manual = workflow("firebase-security.yml")
        self.assertNotIn("  pull_request:", manual)
        self.assertIn("  workflow_dispatch:", manual)
        self.assertIn("  firebase-security:", qa)
        self.assertIn("needs: [build, firebase, validate-source]", qa)
        for owner in (qa, manual):
            self.assertEqual(owner.count("uses: ./.github/actions/firebase-tests"), 1)
        shared = (ROOT / ".github/actions/firebase-tests/action.yml").read_text()
        self.assertEqual(shared.count("emulators:exec"), 1)
        self.assertIn("npm run check && npm test", shared)
        self.assertIn("if: always()", shared)
        self.assertNotIn("firebase deploy", shared)
        self.assertNotIn("firebase deploy", qa)
        self.assertNotIn("PLAY_ACCESS_TOKEN", qa)

    def test_approved_build_needs_exact_main_ci_and_never_deploys(self):
        build = workflow("release-build.yml")
        for name in (
            "Android verification",
            "2-D Android and Firebase multi-environment QA",
            "OPS-08 final main source and release policy verification",
        ):
            with self.subTest(check=name):
                self.assertIn(name, build)
        self.assertIn('if os.environ["FINAL_BATCH_APPROVED"]!="true"', build)
        self.assertIn('sha!=os.environ["GITHUB_SHA"]', build)
        self.assertIn('inputs[mode]=build', build)
        self.assertIn('inputs[ops01_release_approved]=true', build)
        self.assertNotIn('inputs[mode]=deploy', build)

    def test_push_only_audits_and_cannot_sign_or_publish(self):
        internal = workflow("play-internal.yml")
        self.assertIn("  push:\n    branches: [main]", internal)
        self.assertIn("    if: github.event_name == 'push'", internal)
        self.assertIn("github.event_name == 'workflow_dispatch'", internal)
        self.assertNotIn("contains(github.event.head_commit.message", internal)
        self.assertIn('MODE="$REQUESTED_MODE"', internal)
        self.assertIn('"$REQUESTED_APPROVED" != "true"', internal)
        self.assertIn("inputs.ops01_release_approved", internal)
        self.assertIn("play_internal.py check", internal)
        self.assertNotIn("play_internal.py deploy", internal)
        self.assertIn("Verify successful standalone device QA before signing", internal)
        self.assertIn("environment: play-internal", workflow("play-internal-release.yml"))
        audit = internal.split("  audit:", 1)[1].split("  source:", 1)[0]
        for section in (audit, workflow("play-preflight-2f.yml")):
            self.assertNotIn("secrets.PLAY_UPLOAD_", section)
            self.assertNotIn("secrets.FIREBASE_ANDROID", section)
        self.assertIn("verify_closed_readiness.py", workflow("play-preflight-2f.yml"))
        self.assertIn("restore_secrets.py", internal.split("  signed-aab:", 1)[1])

    def test_internal_stage_uses_existing_signed_artifact(self):
        signed = workflow("play-internal-release.yml")
        self.assertIn("  workflow_dispatch:", signed)
        self.assertIn("  BUILD_RUN_ID:", signed)
        self.assertIn("  AAB_SHA256:", signed)
        self.assertIn("  BUILD_WORKFLOW_FILE: .github/workflows/play-internal.yml", signed)
        self.assertIn("PUBLISH_VERIFIED_INTERNAL_AAB", signed)
        self.assertIn("actions/download-artifact@v4", signed)
        self.assertIn("scripts/ops04/internal.py verify", signed)
        self.assertNotIn("bundleRelease", signed)
        self.assertNotIn("  push:", signed)

    def test_separate_build_publish_and_promotion(self):
        internal = workflow("play-internal.yml")
        self.assertIn("options: [check, build]", internal)
        self.assertIn('case "$MODE" in check|build)', internal)
        self.assertIn("inputs.ops01_release_approved == true", internal)
        self.assertIn("needs.source.outputs.mode == 'build'", internal)
        self.assertIn("play_testing_promotion.py inspect", internal)
        for legacy in (internal, workflow("play-closed.yml"), workflow("play-promote-closed.yml")):
            for invalid in ("deploy-and-promote", "internal-publish:", "closed-publish:",
                            "play_internal.py deploy", "play_closed.py deploy", "promote_internal.py promote"):
                self.assertNotIn(invalid, legacy)
        self.assertIn("play_internal.py deploy", workflow("play-internal-release.yml"))
        self.assertIn("environment: play-closed", workflow("play-closed-release.yml"))

    def test_production_compatibility_precedes_publish(self):
        internal = workflow("play-internal-release.yml")
        preflight, publish = internal.split("\n  publish:\n")
        for section in (preflight, publish, workflow("play-closed-release.yml")):
            self.assertIn("firebase_compatibility.py verify", section)
        self.assertLess(publish.index("firebase_compatibility.py verify"), publish.index("play_internal.py deploy"))
        self.assertIn("needs.verify.result == 'success'", publish)

    def test_closed_stage_defaults_to_actual_internal_and_requires_real_closed(self):
        closed = workflow("play-closed-release.yml")
        self.assertRegex(
            closed,
            r"(?s)      internal_track:\n.*?        default: internal\n"
            r"        options: \[internal, qa\]",
        )
        closed_input = closed.split("      closed_track:", 1)[1].split(
            "      final_batch_approved:", 1
        )[0]
        self.assertIn("required: true", closed_input)
        self.assertNotIn("default: alpha", closed_input)
        self.assertIn("PROMOTE_VERIFIED_INTERNAL_VERSION", closed)
        self.assertIn("scripts/ops05/promotion.py check", closed)
        self.assertIn("scripts/ops05/promotion.py promote", closed)
        self.assertNotIn("actions/download-artifact", closed)
        self.assertNotIn("  push:", closed)

    def test_no_unapproved_auto_publisher_introduced(self):
        path = ROOT / "scripts" / "ops07" / "audit.py"
        spec = importlib.util.spec_from_file_location("release_audit", path)
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        self.assertEqual(mod.findings(), [])


if __name__ == "__main__":
    unittest.main()
