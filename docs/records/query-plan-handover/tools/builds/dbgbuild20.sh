#!/bin/bash
# dbgbuild.sh: the working tree's lowering (COMMITTED state) with the counter's lines, compiled by javac into $S/t1/T20dbg; the tree is restored
S=/tmp/claude-0/s/729287805208/scratchpad; cd $S/wt || exit 1
[ -z "$(git status --short)" ] || { echo "tree not clean: commit first"; exit 1; }
python3 $S/apply-debug15.py > /dev/null 2>&1
python3 - <<'PY'
S='/tmp/claude-0/s/729287805208/scratchpad/'
p=S+'wt/core/src/main/java/com/legend/lowering/Plan.java'; s=open(p).read()
old='''                if (v == null) {
                    return false;
                }
                values.add(v);
                copies |= v.copies;'''
if s.count(old)==1:
    s=s.replace(old,'''                if (v == null) {
                    if (why == null || !String.valueOf(why).startsWith("in a value")) { why("a column's value has no plan: " + kind(body)); } // DEBUG-TRIAL3
                    return false;
                }
                values.add(v);
                copies |= v.copies;''')
    open(p,'w').write(s)
else: print('label not added', s.count(old))
PY
bash $S/t1/mk3.sh T20dbg $S/wt
git checkout -- core/src/main/java/com/legend/lowering/Plan.java core/src/main/java/com/legend/lowering/Lowerer.java
git status --short | head -3
ls $S/t1/T20dbg/com/legend/lowering | wc -l
