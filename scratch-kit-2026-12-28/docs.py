# docs.py: writes both pull requests' results into the plan, the hand-over, the descriptions and the private notes
import json, sys
S0='/tmp/claude-0/s/042001204567/scratchpad/'; S=S0+'s6/'; D='docs/records/mapping-compile-2026-12-25/'
n=json.load(open(S+'numbers.json'))   # keys: n-lite-P n-lite-T n-eng-P n-eng-T t-lite-P t-lite-T, each [before, after, change, error]
def cell(k): b,a,c,e=n[k]; return f'{b} | {a} | {c} ({e})'
def pct(k): return f'{n[k][2]} ({n[k][3]})'
def edit(path, subs):
    s=open(path,encoding='utf-8').read()
    for a,b in subs:
        assert s.count(a)==1,(path,s.count(a),a[:90]); s=s.replace(a,b)
    open(path,'w',encoding='utf-8').write(s)
which=sys.argv[1]
if which=='740':
    edit(S0+'wt/p633/'+D+'PLAN.md',[('| 3.2 | One string a name in the tokenizer | same branch, tested | parked |',
      f"| 3.2 | One string a name in the tokenizer, as the reader of a model's JSON has it | `lexer/Names`, one table a source | **done**, pull request 740: one edit in Chromium {pct('n-lite-P')} on projects and {pct('n-lite-T')} on trading at lite's door, {pct('n-eng-P')} and {pct('n-eng-T')} at legend-engine's |")])
    edit(S+'pr-names.md',[('- Timings against `main`: being taken; they go here before this is marked ready.\n',
      f"""- One edit in Chromium against `main`, 240 compiles of each a case, taking turns in one page:

  | Model | Door | `main`, ms | This, ms | Change (standard error) |
  |---|---|---|---|---|
  | Projects | lite's, text | {cell('n-lite-P')} |
  | Trading | lite's, text | {cell('n-lite-T')} |
  | Projects | legend-engine's, JSON | {cell('n-eng-P')} |
  | Trading | legend-engine's, JSON | {cell('n-eng-T')} |
""")])
if which=='741':
    P=S0+'wt/ops/'+D+'PLAN.md'
    edit(P,[('**Counts: 24 done, 1 in progress, 7 not started, 1 waiting on the user, 6 parked** (and 4.6, which comes at the end).',
             '**Counts: 26 done, 1 in progress, 6 not started, 1 waiting on the user, 5 parked** (and 4.6, which comes at the end).'),
      ('''found on the way. The switch (2.2 to 2.7 together) is begun with item 2.2a, its first piece, which is timed before the rest
is built.
''',f'''found on the way. The switch (2.2 to 2.7 together) is begun: item 2.2a, its first piece, and the start of item 2.6 are pull
request 741. One edit at lite's door in Chromium: {pct('t-lite-P')} on projects, {pct('t-lite-T')} on trading.
'''),
      ("| within 2.2's share | in progress, branch `claude/typed-as-written-1798414087` |",
       f"| within 2.2's share | **done**, pull request 741: 4.5% / 7.3% fewer calls and 7.4% / 13.2% fewer bytes in one check at lite's door (2.6's start counted in), {pct('t-lite-P')} / {pct('t-lite-T')} on the clock in Chromium |"),
      ('| 4.1% / 2.4%, and 3.2% / 0% in the build | not started |','| 4.1% / 2.4%, and 3.2% / 0% in the build | begun in pull request 741: a child takes the lines it has of its parent as the parent\'s function holds them, neither looked up nor checked again |'),
      ('| 3.2 | One string a name in the tokenizer | same branch, tested | parked |',"| 3.2 | One string a name in the tokenizer, as the reader of a model's JSON has it | `lexer/Names`, one table a source | **done**, pull request 740 |"),
      ('## The numbers\n\n',f'''## The numbers

### Pull requests 740 and 741, each against `main` (2026-12-28)

`main` (`1ccdba83`) against `main` with one of them, one edit in Chromium, 240 compiles of each build a case, taking turns in
one page. Compare within one table only.

| Pull request | Model | Door | Before, ms | After, ms | Change |
|---|---|---|---|---|---|
| 740, one string a name | Projects | lite's, text | {cell('n-lite-P')} |
| 740 | Trading | lite's, text | {cell('n-lite-T')} |
| 740 | Projects | legend-engine's, JSON | {cell('n-eng-P')} |
| 740 | Trading | legend-engine's, JSON | {cell('n-eng-T')} |
| 741, the forms lite writes state their types | Projects | lite's, text | {cell('t-lite-P')} |
| 741 | Trading | lite's, text | {cell('t-lite-T')} |

741 does the same work as `main` at legend-engine's door, by count (0.00% and -0.03%), so it was not timed there.

''')])
    edit(S+'pr-forms.md',[('- One check of a model at lite\'s door makes 4.3% fewer calls on both large models and allocates 6.4% (projects) and 4.6% (trading) fewer bytes. Legend-engine\'s door does the same work as before, to 0.03%.\n- Timings against `main`: being taken; they go here before this is marked ready.\n',
      f"""- One check of a model at lite's door makes 4.5% (projects) and 7.3% (trading) fewer calls and allocates 7.4% and 13.2% fewer bytes. Legend-engine's door does the same work as before, to 0.03%, so it is not timed.
- One edit in Chromium against `main`, 240 compiles of each a case, taking turns in one page:

  | Model | Door | `main`, ms | This, ms | Change (standard error) |
  |---|---|---|---|---|
  | Projects | lite's, text | {cell('t-lite-P')} |
  | Trading | lite's, text | {cell('t-lite-T')} |
"""),
      ('- A row that gains a column keeps what it knows of the columns it has (`RelationType.with`): each join of a set checked and indexed its whole row again.\n',
       '''- A row that gains a column keeps what it knows of the columns it has (`RelationType.with`): each join of a set checked and indexed its whole row again.
- A set that extends another takes the lines it has of its parent as the parent's function holds them (`ExtendedSet.Parts`): each was looked up, held to its property and walked twice again in every child.
'''),
      ('Item 2.2a of the plan of record,','Item 2.2a, and the start of item 2.6, of the plan of record,')])
print('ok')
