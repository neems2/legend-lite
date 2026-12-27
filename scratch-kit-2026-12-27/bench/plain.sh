#!/usr/bin/env bash
# plain.sh <name> <commit or branch> [lite|engine ..]: the browser modules of a commit as they ship, in chrome/<name>/{lite,engine}; the main tree goes back to where it was
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; S=/tmp/claude-0/s/042001204567/scratchpad/s6; n=$1; c=$2; shift 2; was=$(git branch --show-current)
git checkout -q --detach $c || exit 1
for k in ${@:-lite engine}; do t=planner_dir; [ $k = engine ] && t=engine_planner_dir; bazel build --jobs=3 //wasm:$t 2>&1 | grep "ERROR\|error:" | head -5
mkdir -p $S/chrome/$n/$k; cp -rL bazel-bin/wasm/$t/. $S/chrome/$n/$k/; chmod -R u+w $S/chrome/$n; echo "$n $k $(stat -c %s $S/chrome/$n/$k/classes.wasm) $(date +%H:%M)"; done
git checkout -q $was
