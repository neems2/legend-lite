#!/bin/bash
# t18-count.sh <out>: the counter over the committed tree of $S/wt (three targets), tree restored after
S=/tmp/claude-0/s/729287805208/scratchpad; export PATH=/root/.local/bin:$PATH; cd $S/wt || exit 1
[ -z "$(git status --short)" ] || { echo "tree not clean: commit first"; exit 1; }
python3 $S/apply-debug15.py > /dev/null 2>&1
python3 - <<'EOF'
S='/tmp/claude-0/s/729287805208/scratchpad/'
p=S+'wt/core/src/main/java/com/legend/lowering/Lowerer.java'; s=open(p).read()
old='+ "\\t" + Plan.chain(rr)); } // DEBUG-TRIAL3'
assert s.count(old)==1, s.count(old)
new='+ "\\t" + Plan.chain(rr) + "\\t" + (plan != null ? "" : java.lang.StackWalker.getInstance().walk(fr -> fr.filter(x -> x.getClassName().endsWith("Test") || x.getClassName().contains("Test$")).findFirst().map(x -> x.getClassName().replaceAll(".*\\\\.", "") + "#" + x.getMethodName() + ":" + x.getLineNumber()).orElse("?")))); } // DEBUG-TRIAL3'
s=s.replace(old,new); open(p,'w').write(s)
EOF
bazel test --config=cache_read --jobs=3 --local_test_jobs=2 --test_output=errors --jvmopt=-Dlegend.trial.debug=true --nocache_test_results //core:core_tests_integration //core:core_tests_normalizer //core:core_tests_planner > $1 2>&1
cd $S && python3 $S/t16-tally.py $2 30 > $1.tally 2>&1
cd $S/wt && git checkout -- core/src/main/java/com/legend/lowering/Plan.java core/src/main/java/com/legend/lowering/Lowerer.java
echo "COUNTDONE $(git status --short | wc -l) $(date -u +%H:%M)" >> $1
