# brief729.py <head sha> <out> [<change> [<earlier file>]]: the review brief of PR 729, from the repository's own template
import pathlib, sys
R = '/tmp/claude-0/s/042001204567/scratchpad/wt/p633'
text = pathlib.Path(R + '/tools/ci/AUDIT_BRIEF.md').read_text().split('\n---\n', 1)[1].strip() + '\n'
sha, out = sys.argv[1:3]
change = sys.argv[3] if len(sys.argv) > 3 else f'`git diff origin/main...{sha}`'
earlier = pathlib.Path(sys.argv[4]).read_text() if len(sys.argv) > 4 else 'none'
for k, v in {'number': '729', 'sha': sha, 'tier': '2', 'design': 'docs/designs/2026-12-23-mapping-compile.md', 'effort': 'medium',
             'minutes': '20', 'earlier': earlier, 'change': change}.items():
    text = text.replace('{' + k + '}', v)
pathlib.Path(out).write_text(text); print(out, len(text), [l for l in text.splitlines() if '{' in l and '}' in l])
