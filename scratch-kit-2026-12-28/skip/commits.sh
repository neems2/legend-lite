#!/usr/bin/env bash
# commits.sh <name=variant ...>: for each a scratch commit, on no branch, whose core leaves that part of a check out; prints name and commit
S=/tmp/claude-0/s/042001204567/scratchpad/s6; O=$S/skip; BASE=773219617a4821616776fbdf55046cdf8b90e728; cd /home/user/legend-lite
for nv in "$@"; do n=${nv%%=*}; v=${nv#*=}; export GIT_INDEX_FILE=$O/index.$n; rm -f $GIT_INDEX_FILE; git read-tree $BASE
for f in core/src/main/java/com/legend/{error/Skip,compiler/spec/SpecCompiler,normalizer/MappingNormalizer,normalizer/MappingReferences}.java; do src=$O/src/$f; if [[ $f == *Skip.java ]]; then python3 - $src $O/Skip.$n.java "$v" <<'PY'
import sys
s=open(sys.argv[1]).read(); i=s.index('    private static String read() {')
open(sys.argv[2],'w').write(s[:i].replace('private static final String WHAT = read();','private static final String WHAT = "%s";'%sys.argv[3])+'}\n')
PY
src=$O/Skip.$n.java; fi; git update-index --add --cacheinfo 100644,$(git hash-object -w $src),$f; done
t=$(git write-tree); echo "$n $(git commit-tree $t -p $BASE -m "scratch: a check that leaves out $v, never for a branch")"; unset GIT_INDEX_FILE; done
