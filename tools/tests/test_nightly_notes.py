"""Exercise nightly release notes filtering and paired-PR deduplication without network access."""

import io
import json
import sys
import unittest
import urllib.error
from email.message import Message
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import nightly_notes
from nightly_notes import Commit

WORKFLOW = Path(__file__).resolve().parents[2] / ".github/workflows/nightly.yml"


def pull(
    repo,
    branch,
    merge_sha,
    *,
    merged=True,
    head_repo=None,
    base_ref="main",
    default_branch="main",
):
    return {
        "merged_at": "2026-11-30T12:00:00Z" if merged else None,
        "merge_commit_sha": merge_sha,
        "head": {
            "ref": branch,
            "repo": None if head_repo is False else {"full_name": head_repo or repo},
        },
        "base": {
            "ref": base_ref,
            "repo": {"full_name": repo, "default_branch": default_branch},
        },
    }


def http_error(code, headers=None):
    message = Message()
    for key, value in (headers or {}).items():
        message[key] = value
    return urllib.error.HTTPError("https://api.github.com/test", code, "err", message, None)


class FakeResponse(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False


class NightlyNotesTests(unittest.TestCase):
    def test_workflow_generates_notes_with_nightly_notes_script(self):
        text = WORKFLOW.read_text()
        self.assertIn("python3 tools/nightly_notes.py > notes.md", text)
        self.assertIn("pull-requests: read", text)

    def test_keeps_features_fixes_and_performance_changes(self):
        # ChangeGroupTest.everyLineTheNightlyFilterKeepsBecomesAChange parses these same lines.
        subjects = [
            "feat(inbox): add filters (#177)",
            "fix: close the sheet",
            "perf(design-system): draw less",
            "feat(accounts)!: change account setup",
            "fix!: change defaults",
        ]
        commits = [Commit(f"m{i}", subject) for i, subject in enumerate(subjects)]
        notes = nightly_notes.build_notes(commits, [], "org/mail", "org/core")
        self.assertEqual([f"- {subject}" for subject in subjects], notes)

    def test_omits_internal_changes_and_untyped_commits(self):
        subjects = [
            f"{kind}(inbox): mention feat(inbox): in internal work"
            for kind in ("refactor", "docs", "test", "build", "ci", "chore", "revert")
        ] + ["Merge pull request #10", "update documentation", "feature(inbox): add filters"]
        commits = [Commit(f"m{i}", subject) for i, subject in enumerate(subjects)]
        self.assertEqual([], nightly_notes.build_notes(commits, [], "org/mail", "org/core"))

    def build_with(self, app_commits, core_commits, responses):
        with patch.object(
            nightly_notes, "fetch_json", side_effect=lambda path, **_: responses[path]
        ):
            return nightly_notes.build_notes(app_commits, core_commits, "org/mail", "org/core")

    def test_drops_core_entry_when_paired_pr_shares_branch_name(self):
        app_commits = [
            Commit("m1", "feat(sidebar): pass the app icon style to the sidebar footer (#420)"),
            Commit("m2", "fix(read): fix the People sheet crash (#424)"),
        ]
        core_commits = [
            Commit("c1", "feat(designsystem): match the sidebar owl to the app icon style (#224)"),
            Commit("c2", "feat(designsystem): redraw every symbol in a rounded style (#198)"),
        ]
        responses = {
            "repos/org/mail/pulls?state=closed&sort=updated&direction=desc&per_page=100": [
                pull("org/mail", "feat/sidebar-owl", "m1"),
                pull("org/mail", "fix/people-sheet-key", "m2"),
            ],
            "repos/org/core/pulls?state=closed&sort=updated&direction=desc&per_page=100": [
                pull("org/core", "feat/sidebar-owl", "c1"),
                pull("org/core", "feat/duotone-icons", "c2"),
            ],
        }
        notes = self.build_with(app_commits, core_commits, responses)
        self.assertEqual(
            [
                "- feat(sidebar): pass the app icon style to the sidebar footer (#420)",
                "- fix(read): fix the People sheet crash (#424)",
                "- feat(designsystem): redraw every symbol in a rounded style (#198)",
            ],
            notes,
        )

    def test_keeps_core_entry_when_app_same_branch_commit_is_not_user_facing(self):
        app_commits = [Commit("m1", "refactor(accounts): pass retry callback (#430)")]
        core_commits = [Commit("c1", "fix(accounts): retry failed fetch (#230)")]
        with patch.object(nightly_notes, "fetch_json") as fetch:
            notes = nightly_notes.build_notes(app_commits, core_commits, "org/mail", "org/core")
        self.assertEqual(["- fix(accounts): retry failed fetch (#230)"], notes)
        fetch.assert_not_called()

    def test_does_not_pair_fork_unmerged_or_non_default_branch_prs(self):
        app_commits = [
            Commit("m1", "fix(mail): fork fix (#431)"),
            Commit("m2", "fix(mail): unmerged branch (#432)"),
            Commit("m3", "fix(mail): release branch (#433)"),
            Commit("m4", "fix(mail): deleted fork (#434)"),
        ]
        core_commits = [
            Commit("c1", "fix(designsystem): same name as fork (#231)"),
            Commit("c2", "fix(designsystem): same name as unmerged (#232)"),
            Commit("c3", "fix(designsystem): same name as release (#233)"),
            Commit("c4", "fix(designsystem): same name as deleted fork (#234)"),
        ]
        responses = {
            "repos/org/mail/pulls?state=closed&sort=updated&direction=desc&per_page=100": [
                pull("org/mail", "fix/shared", "m1", head_repo="someone/mail"),
                pull("org/mail", "fix/unmerged", "m2", merged=False),
                pull("org/mail", "fix/release", "m3", base_ref="release-1"),
                pull("org/mail", "fix/deleted", "m4", head_repo=False),
            ],
            "repos/org/mail/commits/m2/pulls": [
                pull("org/mail", "fix/unmerged", "m2", merged=False),
            ],
        }
        notes = self.build_with(app_commits, core_commits, responses)
        self.assertEqual(8, len(notes))

    def test_falls_back_to_commit_pulls_for_commits_outside_recent_page(self):
        app_commits = [Commit("m1", "feat(read): add zen mode (#406)")]
        core_commits = [Commit("c1", "feat(designsystem): show active bar toggle (#213)")]
        responses = {
            "repos/org/mail/pulls?state=closed&sort=updated&direction=desc&per_page=100": [],
            "repos/org/mail/commits/m1/pulls": [pull("org/mail", "feat/zen-bar", "merge-m1")],
            "repos/org/core/pulls?state=closed&sort=updated&direction=desc&per_page=100": [],
            "repos/org/core/commits/c1/pulls": [pull("org/core", "feat/zen-bar", "c1")],
        }
        notes = self.build_with(app_commits, core_commits, responses)
        self.assertEqual(["- feat(read): add zen mode (#406)"], notes)

    def test_fetch_json_retries_anonymously_when_cross_repo_token_is_rejected(self):
        seen_auth = []

        def fake_urlopen(request, timeout=30):
            auth = request.get_header("Authorization")
            seen_auth.append(auth)
            if auth is not None:
                raise http_error(403, {"X-RateLimit-Remaining": "999"})
            return FakeResponse(json.dumps([{"ok": True}]).encode("utf-8"))

        with patch.object(nightly_notes.urllib.request, "urlopen", side_effect=fake_urlopen):
            data = nightly_notes.fetch_json(
                "repos/org/core/pulls", token="repo-token", anonymous_fallback=True
            )
        self.assertEqual([{"ok": True}], data)
        self.assertEqual(["Bearer repo-token", None], seen_auth)

    def test_fetch_json_does_not_retry_on_rate_limit_or_without_fallback(self):
        with (
            patch.object(
                nightly_notes.urllib.request,
                "urlopen",
                side_effect=http_error(403, {"X-RateLimit-Remaining": "0"}),
            ),
            self.assertRaises(urllib.error.HTTPError) as rate_limited,
        ):
            nightly_notes.fetch_json(
                "repos/org/core/pulls", token="repo-token", anonymous_fallback=True
            )
        rate_limited.exception.close()

        with (
            patch.object(
                nightly_notes.urllib.request,
                "urlopen",
                side_effect=http_error(403, {"X-RateLimit-Remaining": "999"}),
            ),
            self.assertRaises(urllib.error.HTTPError) as rejected,
        ):
            nightly_notes.fetch_json(
                "repos/org/mail/pulls", token="repo-token", anonymous_fallback=False
            )
        rejected.exception.close()

    def test_git_commits_uses_range_then_date_then_recent_count(self):
        class Done:
            def __init__(self, returncode):
                self.returncode = returncode

        calls = []

        def fake_check_output(args, text=True):
            calls.append(args)
            return "abc123\x00feat(inbox): add filters (#1)\n"

        with (
            patch.object(nightly_notes.subprocess, "run", return_value=Done(0)),
            patch.object(nightly_notes.subprocess, "check_output", side_effect=fake_check_output),
        ):
            commits = nightly_notes.git_commits(".", "oldsha", "2026-11-29T00:00:00Z")
        self.assertEqual([Commit("abc123", "feat(inbox): add filters (#1)")], commits)
        self.assertIn("oldsha..HEAD", calls[-1])

        with (
            patch.object(nightly_notes.subprocess, "run", return_value=Done(1)),
            patch.object(nightly_notes.subprocess, "check_output", side_effect=fake_check_output),
        ):
            nightly_notes.git_commits(".", "oldsha", "2026-11-29T00:00:00Z")
        self.assertIn("--since=2026-11-29T00:00:00Z", calls[-1])

        with patch.object(nightly_notes.subprocess, "check_output", side_effect=fake_check_output):
            nightly_notes.git_commits(".", "", "")
        self.assertEqual(["-n", "20"], calls[-1][-3:-1])
