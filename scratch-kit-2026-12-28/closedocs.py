d='docs/records/mapping-compile-2026-12-25/'
def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:70])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
p=d+'PLAN.md'
s=open(p,encoding='utf-8').read()
a=s.index('**Counts: 21 done'); b=s.index('## How this plan is kept')
s=s[:a]+'''**Counts: 22 done, none in progress, 7 not started, 1 waiting on the user, 6 parked** (and 4.6, which comes at the end).

**Part 1 is closed.** Its 17 items are done and on `main`: pull requests 601 (`76640d2e`), 628 (`adbb5548`), 633
(`66ab6904`), 662 (`1dc56fe6`), 707 (`40efbc6d`) and 710 (`aa582f1c`), each timed by itself: level or faster in every case
(below). Against the build before this work, legend-engine's door is 7 to 18% faster and lite's 40 to 58%: the first
table under "The numbers".

**Next: part 2.** How it is to be built is with the user (2026-12-27: "Let's talk about the design for phase 2 before we
implement"). Nothing of it is built until they answer.

'''+s[b:]
a=s.index('| 4.4 | Items 1.9 to 1.17'); b=s.index('\n',a)
row=s[a:b]
row=row.replace('**in progress**: pull request 633 holds','**done** `aa582f1c` (2026-12-27). Pull request 633 holds',1)
old=' Items 1.16 and 1.17 are a pull request each. The user\'s go for 633 and 662, 2026-12-26: when the tests pass, the head has a review and the timing is better or neutral |'
assert old in row
row=row.replace(old,''' The user's go for 633 and 662, 2026-12-26: when the tests pass, the head has a review and the timing is better or neutral. Items 1.16 and 1.17 are a pull request each, 707 (`40efbc6d`) and 710 (`aa582f1c`). The review of 710's whole diff found a crash, a filter whose condition takes a join of its own; it is fixed at its cause with one more place like it (`07e4e03a`, `24b197d3`), and the second look passed. The user's go for both, 2026-12-27, on the same three conditions |''')
s=s[:a]+row+s[b:]
a=s.index('### The benchmark of record (2026-12-27)')
s=s[:a]+'''### The benchmark of record: part 1 closed (2026-12-27)

**Legend-engine's door is measured on the model in JSON** (the user, 2026-12-26: "We have to measure against engine in
json not grammar"): Studio sends it a model that way. Lite's door is measured on text, which its own pages send.
Medians, in ms, of one run (five rounds on JSON, three on text):

| Model | Door | Host | legend-engine 4.145.0 | Before this work (`b2525b6d`) | `main` with part 1 (`aa582f1c`) | Change |
|---|---|---|---|---|---|---|
| Projects | legend-engine's, JSON | JVM | 165 | 102 | 97 | -7.4% |
| Projects | legend-engine's, JSON | Chromium | | 259 | 253 | -6.8% (1.3) |
| Trading | legend-engine's, JSON | JVM | 444 | 117 | 98 | -13.2% |
| Trading | legend-engine's, JSON | Chromium | | 281 | 227 | -18.3% (0.9) |
| Projects | lite's, text | JVM | | 264 | 169 | -39.9% |
| Projects | lite's, text | Chromium | | 734 | 407 | -43.3% (1.4) |
| Trading | lite's, text | JVM | | 338 | 161 | -52.5% |
| Trading | lite's, text | Chromium | | 1,017 | 431 | -57.6% (0.8) |

The change on the JVM is the middle of the rounds' own. In Chromium it is the two builds taking turns in one page
(`scripts/pair.sh`; eight launches on JSON, three on text; the standard error over them in brackets), since a tab a build
moves by several percent from one round to the next. On the JVM lite is 1.7 times faster than legend-engine on the
projects model and 4.5 times on the trading model; in the browser it is twice as fast as legend-engine on the JVM on the
trading model and takes 1.5 times as long on the projects model. legend-engine's 165 ms are 44 reading the JSON and 120
compiling; its 444 ms are 38 and 402. Compare within one table only.

### The run before 707 and 710 (2026-12-27)

'''+s[s.index('Medians, in ms, of one run (five rounds on JSON, three on text; the rest as the run below was taken):',a):]
open(p,'w',encoding='utf-8').write(s)
p=d+'HANDOVER.md'
s=open(p,encoding='utf-8').read()
a=s.index('Pull requests 601 (`76640d2e`), 628'); b=s.index('Where `native-claims.tsv` or `ratchets.tsv` conflicts')
s=s[:a]+'''Part 1 is closed: pull requests 601 (`76640d2e`), 628 (`adbb5548`), 633 (`66ab6904`), 662 (`1dc56fe6`), 707 (`40efbc6d`)
and 710 (`aa582f1c`) are on `main`. None is open. What each is worth: `PLAN.md`, "The numbers".

**How each lands:** merge `main`, time it by itself (rule 4 of the plan), have its whole diff reviewed
(`tools/ci/AUDIT_BRIEF.md`, the report posted on the pull request), land it on a green CI. Push only when its CI is
idle. Watch `main` after each. The user's go covered part 1's; their word on the one-seam scoreboard (2026-12-26, "Yes on
scoreboard count") covered the count 601 raised and its three totals, nothing else on a strict ledger.

'''+s[b:]
open(p,'w',encoding='utf-8').write(s)
