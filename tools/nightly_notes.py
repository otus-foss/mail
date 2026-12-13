"""Build nightly release notes, dropping Core entries whose branch also landed in the app."""

import json
import os
import re
import subprocess
import urllib.error
import urllib.request
from dataclasses import dataclass

USER_FACING = re.compile(r"(?:feat|fix|perf)(?:\([^)]*\))?!?: .+")
API_BASE = "https://api.github.com"
API_HEADERS = {
    "Accept": "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "otus-nightly-notes",
}


@dataclass(frozen=True)
class Commit:
    sha: str
    subject: str


def is_user_facing(subject: str) -> bool:
    return USER_FACING.fullmatch(subject) is not None


def is_ancestor(checkout: str, commit: str) -> bool:
    done = subprocess.run(
        ["git", "-C", checkout, "merge-base", "--is-ancestor", commit, "HEAD"],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        check=False,
    )
    return done.returncode == 0


def git_commits(checkout: str, previous: str, previous_date: str) -> list[Commit]:
    """Commits since the preceding release, falling back to date or recent history."""
    if previous and is_ancestor(checkout, previous):
        range_args = [f"{previous}..HEAD"]
    elif previous_date:
        range_args = [f"--since={previous_date}"]
    else:
        range_args = ["-n", "20"]
    output = subprocess.check_output(
        ["git", "-C", checkout, "log", *range_args, "--format=%H%x00%s"],
        text=True,
    )
    commits = []
    for line in output.splitlines():
        if "\x00" in line:
            sha, subject = line.split("\x00", 1)
            commits.append(Commit(sha, subject))
    return commits


def fetch_json(path: str, token: str | None = None, *, anonymous_fallback: bool = False):
    """GET a GitHub REST API path, retrying anonymously on cross-repo token rejections."""

    def request(auth_token: str | None):
        headers = dict(API_HEADERS)
        if auth_token:
            headers["Authorization"] = f"Bearer {auth_token}"
        req = urllib.request.Request(f"{API_BASE}/{path}", headers=headers)
        with urllib.request.urlopen(req, timeout=30) as response:
            return json.loads(response.read().decode("utf-8"))

    try:
        return request(token)
    except urllib.error.HTTPError as error:
        if (
            anonymous_fallback
            and token
            and error.code in (403, 404)
            and error.headers.get("X-RateLimit-Remaining") != "0"
        ):
            error.close()
            return request(None)
        raise


def partner_branch(pull: dict) -> str | None:
    """Head branch name of a merged same-repo PR to the default branch, or None."""
    if not pull.get("merged_at"):
        return None
    head = pull.get("head") or {}
    base = pull.get("base") or {}
    head_repo = (head.get("repo") or {}).get("full_name")
    base_repo = base.get("repo") or {}
    if not head_repo or head_repo != base_repo.get("full_name"):
        return None
    default_branch = base_repo.get("default_branch")
    if default_branch and base.get("ref") != default_branch:
        return None
    return head.get("ref") or None


def branches_for_commits(
    repo: str,
    commits: list[Commit],
    *,
    token: str | None = None,
    anonymous_fallback: bool = False,
) -> dict[str, set[str]]:
    """Map each commit SHA to the same-repo PR branch name(s) that landed it."""
    if not commits:
        return {}
    recent = fetch_json(
        f"repos/{repo}/pulls?state=closed&sort=updated&direction=desc&per_page=100",
        token=token,
        anonymous_fallback=anonymous_fallback,
    )
    by_merge_sha: dict[str, set[str]] = {}
    seen_merge_shas: set[str] = set()
    for pull in recent:
        merge_sha = pull.get("merge_commit_sha")
        if pull.get("merged_at") and merge_sha:
            seen_merge_shas.add(merge_sha)
            branch = partner_branch(pull)
            if branch:
                by_merge_sha.setdefault(merge_sha, set()).add(branch)

    result: dict[str, set[str]] = {}
    for commit in commits:
        if commit.sha in seen_merge_shas:
            result[commit.sha] = set(by_merge_sha.get(commit.sha, ()))
            continue
        pulls = fetch_json(
            f"repos/{repo}/commits/{commit.sha}/pulls",
            token=token,
            anonymous_fallback=anonymous_fallback,
        )
        exact = {
            branch
            for pull in pulls
            if pull.get("merge_commit_sha") == commit.sha and (branch := partner_branch(pull))
        }
        result[commit.sha] = exact or {
            branch for pull in pulls if (branch := partner_branch(pull)) is not None
        }
    return result


def build_notes(
    app_commits: list[Commit],
    core_commits: list[Commit],
    app_repo: str,
    core_repo: str,
    *,
    token: str | None = None,
) -> list[str]:
    """Return user-facing note lines, omitting Core PRs paired with an app PR on the same branch."""
    app_kept = [commit for commit in app_commits if is_user_facing(commit.subject)]
    core_kept = [commit for commit in core_commits if is_user_facing(commit.subject)]
    if app_kept and core_kept:
        app_branches = {
            branch
            for branches in branches_for_commits(app_repo, app_kept, token=token).values()
            for branch in branches
        }
        if app_branches:
            core_branches = branches_for_commits(
                core_repo,
                core_kept,
                token=token,
                anonymous_fallback=core_repo != app_repo,
            )
            core_kept = [
                commit
                for commit in core_kept
                if not (core_branches.get(commit.sha, set()) & app_branches)
            ]
    return [f"- {commit.subject}" for commit in (*app_kept, *core_kept)]


def main() -> None:
    app_repo = os.environ["APP_REPO"]
    core_repo = os.environ["CORE_REPO"]
    previous_date = os.environ.get("PREVIOUS_DATE", "")
    app_commits = git_commits(
        os.environ.get("APP_CHECKOUT", "."),
        os.environ.get("PREVIOUS_MAIL", ""),
        previous_date,
    )
    core_commits = git_commits(
        os.environ.get("CORE_CHECKOUT", "core"),
        os.environ.get("PREVIOUS_META", ""),
        previous_date,
    )
    lines = build_notes(
        app_commits,
        core_commits,
        app_repo,
        core_repo,
        token=os.environ.get("GH_TOKEN") or None,
    )
    if lines:
        print("\n".join(lines))


if __name__ == "__main__":
    main()
