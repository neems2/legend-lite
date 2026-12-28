#!/usr/bin/env bash
# showall.sh <name>: the typed functions of every worked program in full, of the build cg-<name>, into s2/show-<name>/answers
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; . $S/agg/env.sh; jars=$(ls $S/time/jars/*.jar | tr '\n' ':'); n=$1; o=$S/s2/show-$n; c=$S/cg-$n/classes; r=$S0/wt/ops
rm -rf $o; mkdir -p $o/programs $o/answers
"$J/javac" -nowarn -proc:none -cp "$c:$jars" -d $o/programs $S/s2/showsrc/*.java 2>&1 | grep -v "^Note" | head
"$J/java" -XX:+UseSerialGC -Xss256m -Xmx3500m -Duser.timezone=GMT -cp "$c:$r/core/src/main/resources:$r/core/src/main/edge:$jars:$o/programs" com.legend.compiler.spec.Fingerprint $o/answers $S0/hand/work/trading.pure > $o/log 2>&1; echo "$n exit $? $(ls $o/answers | wc -l) files $(du -sh $o/answers | cut -f1)"
