# brief710.py <head sha> <out> <own|whole> [earlier]: the review brief of PR 710, from the repository's own template
import pathlib, sys
R = '/tmp/claude-0/s/042001204567/scratchpad/wt/p633'
text = pathlib.Path(R + '/tools/ci/AUDIT_BRIEF.md').read_text().split('\n---\n', 1)[1].strip() + '\n'
sha, out, kind = sys.argv[1:4]
change = {'own': f'its own commits on top of PR #707 (`git rev-list --reverse {sha} --not origin/main origin/claude/resolved-at-load-views-1798330000`, each read by `git show`; together `git diff origin/claude/resolved-at-load-views-1798330000...{sha}`)',
          'whole': f'`git diff origin/main...{sha}`'}[kind]
for k, v in {'number': '710', 'sha': sha, 'tier': '2', 'design': 'docs/designs/2026-12-25-a-mapping-is-resolved-once-at-load.md', 'effort': 'medium',
             'minutes': '20', 'earlier': sys.argv[4] if len(sys.argv) > 4 else 'none', 'change': change}.items():
    text = text.replace('{' + k + '}', v)
pathlib.Path(out).write_text(text); print(out, len(text), [l for l in text.splitlines() if '{' in l and '}' in l])
