# numbers729.py <"A to B (x% (e))" of the trading model as JSON in Chromium>: the head's timing into the plan and the description
import sys,textwrap
tj=sys.argv[1]; S='/tmp/claude-0/s/042001204567/scratchpad/s6'
fill=lambda t: textwrap.fill(t,122,break_long_words=False,break_on_hyphens=False)
p='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/PLAN.md'; s=open(p,encoding='utf-8').read()
a="A made-up model, a hundred mappings that each include one of a hundred inheritance sets"
assert s.count(a)==1
s=s.replace(a,fill("The same item at its head (`d98bbd81`, 2026-12-27), against the `main` merged into it (`ad488012`): level in all eight "
 "cases. The machine was slower and less even that day, so on the JVM both builds ran at the same moment, two cores each, the cores swapped every round: "
 "projects as JSON 174 ms to 177 (+0.9% by round, 36 rounds), trading 166 to 165 (-2.0%, 24), as text projects 249 to 245 (-1.5%, 12) and trading "
 "293 to 279 (-3.5%, 12), standard errors 1.3 to 2.2. In Chromium, the two builds in turn in one tab: projects as JSON 283 to 283 (0.0% (1.8)), trading "
 +tj+", as text projects 549 to 529 (-3.6% (3.3)) and trading 522 to 517 (-1.0% (1.9)). Counted, one compile allocates 0.0% to 0.1% more bytes in "
 "0.2% to 0.3% more calls.")+"\n\n"+a)
open(p,'w',encoding='utf-8').write(s)
b=open(S+'/s2/body-now.md',encoding='utf-8').read()
i=b.index("- **Speed:** level in all eight cases"); j=b.index("- **What the first CI run found:**")
b=b[:i]+textwrap.fill("- **Speed:** timed at the head (`d98bbd81`) against the `main` merged into it (`ad488012`): level in all eight cases (both models, as JSON and as text). "
 "On the JVM, both builds at the same moment, two cores each: projects as JSON 174 ms to 177 (+0.9%), trading 166 to 165 (-2.0%), as text 249 to 245 (-1.5%) and "
 "293 to 279 (-3.5%), standard errors 1.3 to 2.2%. In Chromium, both in turn in one tab: 283 to 283 (0.0% (1.8)), "+tj+", as text 549 to 529 (-3.6% (3.3)) and 522 to 517 "
 "(-1.0% (1.9)). Counted, a compile allocates at most 0.1% more in 0.2 to 0.3% more calls.",122,subsequent_indent='  ',break_long_words=False,break_on_hyphens=False)+"\n"+b[j:]
a="which legend-engine refuses and `main` answers of any grouped set it supports | refused | answered, not as legend-engine does |\n"
assert b.count(a)==1
b=b.replace(a,a+"\n"+textwrap.fill("**One difference recorded with it.** A graph fetch over a `~groupBy` set had no register row, though `main` answers it. The user ruled on it, 2026-12-27, as "
 "for `~distinct`: lite's own code answers, code of legend-engine's edition is refused in plain words. The row is `grouped-set-graph-fetch`; the refusal is not built yet, for "
 "either kind, so that edition answers too for now.",122,break_long_words=False,break_on_hyphens=False)+"\n")
k=b.index("It moves tests' answers, so it lands on the user's word."); b=b[:k]+"""It moves tests' answers, so it lands on the user's word.

---

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_0195rQEoUHi4xVPxKuztWYvk
"""
open(S+'/s2/body-new.md','w',encoding='utf-8').write(b)
