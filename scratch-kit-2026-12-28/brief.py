# brief.py <PR number> <design> <head sha> <out> [<change> [<earlier file>]]: a pull request's review brief, from the repository's own template
import pathlib, sys
R = '/tmp/claude-0/s/042001204567/scratchpad/wt/ops'
text = pathlib.Path(R + '/tools/ci/AUDIT_BRIEF.md').read_text().split('\n---\n', 1)[1].strip() + '\n'
number, design, sha, out = sys.argv[1:5]
change = sys.argv[5] if len(sys.argv) > 5 else f'`git diff origin/main...{sha}`'
earlier = pathlib.Path(sys.argv[6]).read_text() if len(sys.argv) > 6 else 'none'
for k, v in {'number': number, 'sha': sha, 'tier': '2', 'design': design, 'effort': 'medium',
             'minutes': '20', 'earlier': earlier, 'change': change}.items():
    text = text.replace('{' + k + '}', v)
pathlib.Path(out).write_text(text); print(out, len(text), [l for l in text.splitlines() if '{' in l and '}' in l])
