#!/usr/bin/env bash
# once the comparison of the second commit has ended: its speed on the JVM against main, then the noisy case again
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench
while pgrep -f "s2/check.sh c2" > /dev/null; do sleep 3; done
bash $B/jvmbuild.sh c2 $1
rm -rf $B/turns/ask-c2 $B/turns/c2.txt*
mkdir -p $B/turns/ask-c2; $B/jdk/bin/javac -nowarn -proc:none -cp "$B/jvm/c2/classes:$(ls $S/time/jars/*.jar | tr '\n' ':')" -d $B/turns/ask-c2 $B/turns/Ask.java
for model in projects trading; do
  bash $B/turns/turns.sh both c2 $B/turns/c2.txt.$model.a lite $model 3 0,1 &
  bash $B/turns/turns.sh both c2 $B/turns/c2.txt.$model.b lite $model 3 2,3 & wait
  cat $B/turns/c2.txt.$model.[ab] >> $B/turns/c2.txt; done
python3 $B/turns/sum.py $B/turns/c2.txt; date -u +%H:%M:%S
rm -f $B/turns/again.txt*
bash $B/turns/turns.sh s739 both $B/turns/again.txt.a json trading 5 0,1 &
bash $B/turns/turns.sh s739 both $B/turns/again.txt.b json trading 5 2,3 & wait
cat $B/turns/again.txt.[ab] > $B/turns/again.txt; python3 $B/turns/sum.py $B/turns/again.txt; date -u +%H:%M:%S
