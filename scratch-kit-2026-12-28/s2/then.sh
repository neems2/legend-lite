#!/usr/bin/env bash
# the comparison of the corrected first commit, then the two merged changes on the JVM, one after another
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench
bash $S/s2/check.sh c1d 2>&1
bash $B/jvmbuild.sh both 773219617a4821616776fbdf55046cdf8b90e728
rm -rf $B/turns/both.txt* $B/turns/ask-both; mkdir -p $B/turns/ask-both
$B/jdk/bin/javac -nowarn -proc:none -cp "$B/jvm/both/classes:$(ls $S/time/jars/*.jar | tr '\n' ':')" -d $B/turns/ask-both $B/turns/Ask.java
for mode in lite json; do for model in projects trading; do
  bash $B/turns/turns.sh s739 both $B/turns/both.txt.$mode.$model.a $mode $model 5 0,1 &
  bash $B/turns/turns.sh s739 both $B/turns/both.txt.$mode.$model.b $mode $model 5 2,3 & wait
  cat $B/turns/both.txt.$mode.$model.[ab] >> $B/turns/both.txt; date -u +%H:%M:%S; done; done
python3 $B/turns/sum.py $B/turns/both.txt
