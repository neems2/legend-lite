#!/usr/bin/env bash
# plain.sh <name> <commit or branch> [lite|engine ..]: the browser modules of a commit as they ship, in chrome/<name>/{lite,engine}; the main tree goes back to where it was. A build that fails copies nothing.
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; S=/tmp/claude-0/s/042001204567/scratchpad/s6; n=$1; c=$2; shift 2; was=$(git branch --show-current); bad=0
git checkout -q --detach $c || exit 1
for k in ${@:-lite engine}; do t=planner_dir; [ $k = engine ] && t=engine_planner_dir; rm -rf $S/chrome/$n/$k
if bazel build --jobs=3 //wasm:$t > $S/chrome/plain-$n-$k.log 2>&1; then mkdir -p $S/chrome/$n/$k; cp -rL bazel-bin/wasm/$t/. $S/chrome/$n/$k/; chmod -R u+w $S/chrome/$n; echo "$n $k $(stat -c %s $S/chrome/$n/$k/classes.wasm) $(md5sum < $S/chrome/$n/$k/classes.wasm | cut -c1-8) $(date +%H:%M)"; else bad=1; echo "$n $k FAILED"; grep "ERROR\|error:" $S/chrome/plain-$n-$k.log | head -5 | cut -c1-200; fi; done
git checkout -q $was; exit $bad
