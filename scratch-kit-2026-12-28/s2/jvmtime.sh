#!/usr/bin/env bash
# jvmtime.sh <name> <commit> [base] [launches]: a commit's compiler built and timed in lite mode against <base>, both models
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; n=$1; base=${3:-both}; k=${4:-3}
[ -d $B/jvm/$n/classes ] && [ -d $B/turns/ask-$n ] || { bash $B/jvmbuild.sh $n $2; rm -rf $B/turns/ask-$n; mkdir -p $B/turns/ask-$n; $B/jdk/bin/javac -nowarn -proc:none -cp "$B/jvm/$n/classes:$(ls $S/time/jars/*.jar | tr '\n' ':')" -d $B/turns/ask-$n $B/turns/Ask.java; }
o=$B/turns/$n-$base.txt; rm -f $o*
for model in projects trading; do
  bash $B/turns/turns.sh $base $n $o.$model.a lite $model $k 0,1 &
  bash $B/turns/turns.sh $base $n $o.$model.b lite $model $k 2,3 & wait
  cat $o.$model.[ab] >> $o; done
python3 $B/turns/sum.py $o; date -u +%H:%M:%S
