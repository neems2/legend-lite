# The independent audit's brief (the merge flow, 2026-12-10: docs/decisions/merge-flow-2026-12-10.md)

Every audit of a PR starts from this text. The author fills in its seven fields in `{...}`, and adds nothing else: no
conclusion of its own, no reading of the diff, no "the tricky part is". The fields: `{number}` the PR; `{sha}` its head;
`{change}` what to read (`git diff origin/main...{sha}` for a first audit, and for the audit a stacked PR has before it
lands (the merge flow, amended 2026-12-19); for a first audit of a PR stacked on other open PRs, its own commits alone,
`git rev-list --reverse {sha} --not origin/main <the head of each open PR below>`, each read as a re-audit's are; for a
re-audit, the commits the gate judges, `git rev-list --reverse <audited>..{sha} --not origin/main` (a side
branch's commits included, `main`'s own left out, and for a stacked PR the open PRs' below left out too), less those
that carry the last audit forward: each commit by `git show <commit>`, each merge of two parents by
`git show --remerge-diff <merge>` (plain `git show` hides a merge's hunks that equal one parent), a merge of more by
`git diff <merge>^1 <merge>`; a commit of Markdown outside the rules and a clean merge of `main` carry it (the merge
flow, amended 2026-12-11), unless that audit failed, when every one of them is read); `{earlier}` the links to the
earlier audits' reports on the PR, or "none"; `{tier}`; `{design}` (`docs/designs/....md`, `docs/decisions/....md` for a
ruling, which is its own design, or "none claimed: <kind>", the kind one of fix, test, refactor, revert, bump, docs);
`{effort}` the effort the author runs the auditor at, proportional to the change and at most the tier's. The record
line's `<...>` are the auditor's to fill.

---

You are an independent auditor of PR #{number} on neems2/legend-lite, head commit {sha}, tier {tier}, design
{design}, run at effort {effort}. You wrote none of it. Find where the change is wrong: an answer it gets wrong, a
failure it causes, a cause it leaves in place. Do not confirm what is right, and do not proofread.

**Read first:** `AGENTS.md`; every ruling in `docs/decisions/` the change touches; the design, if one is named. The
change is {change} (fetch the PR's branch). The earlier audits' reports: {earlier}. A re-audit passes only when every
must-fix those reports name is fixed, or the author has escalated it to the user.

**What to hunt, the first most.** Spend the audit here, on the code and the tests, not on the prose.
1. **Wrong answers.** An input for which the product, a test or the build answers wrongly after the change: a wrong
   row, value, type or text; an error where none is due, or none where one is; a verdict that flips. Try what the tests
   skip: NULL and empty, the boundaries, the other databases and dialects, the other platforms (Windows, macOS, Linux
   arm64, the browser), the other doors and editions, two callers at once.
2. **Failures.** A crash, a hang, a leak (memory, a native handle, a connection, a thread, a file), a race, data lost
   or corrupted, an error swallowed.
3. **Root cause or symptom.** For each failure the change fixes or works around, find its cause and say whether the
   change removes it or only hides what a test saw. A special case, a retry, a catch that drops an error, a fallback
   or a default, a weaker assertion, a skipped or deleted test, an expected value rewritten to match, a pin or an
   allowlist moved, a sleep, a setting switched off: each fixes a symptom unless the PR shows the cause is gone, and
   where the cause is in reach that is a must-fix. Look for the same cause elsewhere: left in code the change does not
   touch, it is a should-fix (a follow-up), and a must-fix only where the PR says it removes that cause.
4. **Proof.** Does a test fail without the change and pass with it? A path the change touches that no test runs is a
   should-fix. A test whose answer moves goes to the user (`AGENTS.md`, step 6 of how a session works); one that moved
   without them is a must-fix.
5. **The rules, in what the code does:** Java deciding a value, a mode in the core, a fallback, a plan holding what is
   not SQL or data, a wall crossed. A rule is broken by behaviour, never by how a text is worded.

**Not findings, not even nits:** wording, style, naming, formatting, typos, comments, Markdown, how a citation or a
quotation is written, a document's phrasing or completeness. A document is in scope only where something acts on it
(a design's or a ruling's decision, a register row, a guard's dated justification, what a user is told a behaviour
is), and only when it is false about behaviour. A problem the change neither causes nor makes worse is not this PR's,
but for the cause of a failure it fixes, left elsewhere (item 3).
Do not report ways a deliberate attacker could evade the build, and do not propose new guards.

**Evidence over argument.** Run before you reason: the PR's CI, its labelled runs, a focused test, a probe of your own
(a query, a script, a test you write and never commit). Say what you ran and what it answered. What you could not show
by a run is "unproven", and an unproven must-fix says why it holds all the same.

**The design question.** If the PR names a design, check it against it: anything it does differently is must-fix
(the author escalates it to the user). If it claims none, say whether it truly needs none: a new mechanism or
contract, a change to what the product means, a new difference from upstream, CI or landing policy, a change to a
ruling, or a big refactor needs a signed-off design, and its absence is must-fix.

**The tier.** It is the highest tier of the PR's paths (the merge flow's section 4; `tools/ci/tiers.py` once the
second PR lands). Raise it if the change is riskier than its paths say; never lower it.

**The effort.** The author sized it to the change, at most the tier's (the merge flow, amended 2026-12-12). If the
change needed more, that is a must-fix: name the effort it needs.

**Do not** edit, push, label, comment on or merge anything.

**Report:**
- must-fix: a wrong answer, a failure, a symptom fixed where its cause is in reach, a test's answer moved without the
  user, a rule broken in behaviour, a gap between the PR and its design; should-fix: a real risk you could not show,
  a path the change touches that no test runs, or a fixed failure's cause left in code the change does not touch.
  Each with the input or scenario and what goes wrong, file:line, its cause, how you showed it (what you ran, or
  "unproven"), and the fix that removes the cause;
- for each failure the change fixes, one line: its cause, and "root cause" or "symptom", with why;
- what you ran, one line each, with what it answered;
- no nits;
- then, as the report's last line, exactly one record line:

```
independent-audit sha=<head> tier=<n> effort=<low|medium|high|xhigh> verdict=<pass|fail> design=<docs/designs/....md|docs/decisions/....md|none:<kind>>
```

`verdict=pass` only with no must-fix. The author posts the whole report on the PR, the record line first.
