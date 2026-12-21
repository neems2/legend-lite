"""WHAT A PR (OR A PUSH TO MAIN) RUNS BEYOND LINUX x86 (the simple nightly, 2026-12-09:
docs/records/ci-clean-sheet-2026-12-07/NIGHTLY-SIMPLE.md). gate.yml's plan job.

    python3 pr_plan.py   (environment: EVENT, LABELS, PLATFORMS, FORK; for `tests`, GITHUB_REPOSITORY, GH_TOKEN, PR,
                          ACTION, HEAD_SHA, MG_BASE, MG_HEAD, SHA, REPO_ID; writes to $GITHUB_OUTPUT)

PRs never read the night: the night and the PRs share only the cache. What joins is asked for:
- `macos`, `windows`, `linux-arm`: the whole platform, by the label `run-platforms`, or a dispatch's `platforms` (since
  2026-12-21 gate.yml runs each, on a PR, as the night does: a build stage, early shards, late shards);
- `heavy`: the nightly's extra lanes (//gates:nightly_extra: the measurements and the scale tests, since CI where Bazel
  judges' PR 5, 2026-12-10, moved the heavy correctness tests -- the server databases, PCT's other lanes, the corpora --
  into the lanes every PR runs), by the label `run-heavy`;
- `cloud`: the cloud databases, by the label `run-cloud`, never on a fork's PR (it gets no secrets: its jobs could only
  fail).
- `tests`: whether the run tests anything at all (the merge flow, 2026-12-10: docs/decisions/merge-flow-2026-12-10.md,
  section 6). Not for a PR or a merge-queue entry that only adds or edits what no test reads (Markdown, which
  //tools/guards:markdown_inputs_test holds no test reads, and a root progress*.txt: the paths gate.yml once ignored;
  a deleted or renamed one is tested, since a BUILD rule may name it: //python:wheel_test reads
  //:THIRD_PARTY_NOTICES.md),
  so `gates green` reports on a documentation PR in a minute; not for a push to main of a commit the merge queue
  already tested green, so the queue's run replaces main's instead of adding one; and not for a label put on or taken
  off a PR when a green run of the gates on the PR's head commit, for this PR, already ran every part the labels now ask
  for (2026-12-21: docs/designs/2026-12-21-platforms-like-the-night.md; the user: "see if there is way to not rerun
  again when take label off", then "Yes do both CI fixes please"): a label asks to run more or less, never to test the
  same commit again, so taking `run-platforms` off after its green run, or putting on a label no job reads, tests
  nothing. When it is false every other value is false too. A read that fails, or a change too large to list, tests.
Every value written is `true` or `false`.
"""

import fnmatch
import json
import os
import sys

import gh
import tiers

WHOLE = ("macos", "windows", "linux-arm")
GATE = ".github/workflows/gate.yml"
# a pull request's label events (gate.yml's `types`): a request to run more or less, never to test the same commit again
LABEL_ACTIONS = ("labeled", "unlabeled")
# THE PARTS A RUN OF THE GATES HOLDS, each by the jobs of gate.yml that call gates-run.yml for it: Linux x86-64 always,
# the rest as `plan` asks. A run ran a part when each of its callers ran a job that succeeded.
PARTS = {
    "linux": ("linux-build", "linux-early", "linux"),
    "macos": ("macos-build", "macos-early", "macos"),
    "windows": ("windows-build", "windows-early", "windows"),
    "linux-arm": ("linux-arm-build", "linux-arm-early", "linux-arm"),
    "heavy": ("linux-heavy-early", "linux-heavy"),
    "cloud": ("cloud",),
}
# the name of gates-run.yml's matrix job (`<caller> / lane matrix`): it succeeds before any of its caller's tests runs
MATRIX = " / lane matrix"


# Markdown whose text a test reads: an edit to one is tested. The list is tools/ci/tiers.py's (a hand list: a second
# such file is tested only once it is named there; markdown_inputs_test's blind spot is its own follow-up)
READ_BY_TESTS = tiers.READ_BY_TESTS
# a file the change adds or edits; a deleted or renamed one may be named by a BUILD rule (the audit of #205, S3)
EDITS = ("added", "modified", "changed")


def inert(path, status="modified"):
    """A change no test reads: an added or edited path gate.yml's paths-ignore once listed, but the Markdown a test
    reads."""
    if path in READ_BY_TESTS or status not in EDITS:
        return False
    return path.endswith(".md") or ("/" not in path and fnmatch.fnmatchcase(path, "progress*.txt"))


def tests_needed(event, changed, queue_tested):
    """`changed` is the change's (path, status) pairs, or None when unknown; `queue_tested`, whether a push's commit
    passed the queue."""
    if event == "push" and queue_tested:
        return False
    if event in ("pull_request", "merge_group") and changed and all(inert(p, s) for p, s in changed):
        return False
    return True


def plan(event, labels, platforms, fork, tests=True):
    if event == "workflow_dispatch":
        out = {p: platforms in ("all", p) for p in WHOLE}
        out.update(heavy=False, cloud=False, tests=True)
        return out
    out = {p: tests and "run-platforms" in labels for p in WHOLE}
    out.update(heavy=tests and "run-heavy" in labels, cloud=tests and "run-cloud" in labels and not fork, tests=tests)
    return out


def _pairs(files):
    return [(x, f.get("status", "")) for f in files for x in (f["filename"], f.get("previous_filename")) if x]


def changed_paths(api, event, env):
    """The change's (path, status) pairs (both names of a rename), or None when they cannot be listed."""
    if event == "pull_request":
        paths = []
        for page in range(1, 31):
            got = api.get("repos/%s/pulls/%s/files?per_page=100&page=%d" % (api.repo, env["PR"], page))
            paths += _pairs(got)
            if len(got) < 100:
                return paths
        return None
    if event == "merge_group":
        files = api.get("repos/%s/compare/%s...%s" % (api.repo, env["MG_BASE"], env["MG_HEAD"])).get("files") or []
        # the compare lists at most 300 files: a longer change is tested
        return None if len(files) >= 300 else _pairs(files)
    return None


def queue_tested(api, sha, repo_id):
    runs = api.get("repos/%s/actions/runs?head_sha=%s&event=merge_group&status=success&per_page=100"
                   % (api.repo, sha))["workflow_runs"]
    return any(r.get("path") == GATE and (r.get("head_repository") or {}).get("id") == repo_id for r in runs)


def asked(out):
    """The parts a plan's values ask for: Linux x86-64, and each other part it turns on."""
    return ["linux"] + [p for p in PARTS if p != "linux" and out.get(p)]


def ran(jobs, parts):
    """Whether a green run's jobs ran every part named: each of the part's callers ran a job, not its matrix job, that
    succeeded. A caller the run skipped is one job of its own name, never `<caller> / ...`; a platform as gate.yml ran
    it until 2026-12-21 (one job a lane, no stage) has no `<p>-build` job, so it ran no part of today's."""
    done = {j["name"].split(" / ", 1)[0] for j in jobs
            if " / " in j.get("name", "") and not j["name"].endswith(MATRIX) and j.get("conclusion") == "success"}
    return all(c in done for p in parts for c in PARTS[p])


def covering_run(api, env, parts):
    """A green run of the gates on this pull request's head commit, for this pull request, that ran every part named;
    None if there is none. A fork's PR finds none: GitHub lists no pull request on a fork's run."""
    pr = int(env["PR"])
    sha = env["HEAD_SHA"]
    runs = api.get("repos/%s/actions/runs?head_sha=%s&event=pull_request&status=success&per_page=100"
                   % (api.repo, sha))["workflow_runs"]
    for r in runs:
        if r.get("path") != GATE or r.get("head_sha") != sha or r.get("conclusion") != "success" \
                or pr not in [p.get("number") for p in r.get("pull_requests") or []]:
            continue
        if ran(api.jobs(r["id"]), parts):
            return r
    return None


def decide_tests(api, event, env, parts=("linux",)):
    """`parts`: what the labels ask for (`asked`), read on a label event alone."""
    try:
        if event == "push":
            return tests_needed(event, None, queue_tested(api, env["SHA"], int(env["REPO_ID"])))
        if not tests_needed(event, changed_paths(api, event, env), False):
            return False
        if event == "pull_request" and env.get("ACTION") in LABEL_ACTIONS:
            r = covering_run(api, env, parts)
            if r:
                print("::notice ::nothing to test: a label was put on or taken off, and run %s, green on this commit, "
                      "already ran what the labels ask for (%s)" % (r.get("html_url") or r["id"], ", ".join(parts)))
                return False
        return True
    except (gh.ApiError, KeyError, ValueError, TypeError) as e:
        print("::warning ::could not tell what the change touches or what ran on it (%s): testing everything" % e)
        return True


def main():
    env = os.environ
    try:
        labels = [l for l in json.loads(env.get("LABELS") or "[]") or [] if isinstance(l, str)]
    except ValueError:
        labels = []
    event = env.get("EVENT", "")
    fork = env.get("FORK") == "true"
    tests = True
    if event in ("pull_request", "merge_group", "push"):
        tests = decide_tests(gh.GitHub.from_env(), event, env, asked(plan(event, labels, "", fork)))
    out = plan(event, labels, env.get("PLATFORMS", ""), fork, tests)
    with open(env["GITHUB_OUTPUT"], "a", encoding="utf-8") as f:
        for k, v in out.items():
            f.write("%s=%s\n" % (k, "true" if v else "false"))
    for k, v in out.items():
        print("%s: %s" % (k, v))
    return 0


if __name__ == "__main__":
    sys.exit(main())
