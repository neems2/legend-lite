S0=/tmp/claude-0/s/042001204567/scratchpad; S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; R=repos/neems2/legend-lite
for mode in lite json; do o=$B/turns/m743-$mode.txt; rm -f $o*
  for model in projects trading; do bash $B/turns/turns.sh m742 m743 $o.$model.a $mode $model 3 0,1 & bash $B/turns/turns.sh m742 m743 $o.$model.b $mode $model 3 2,3 & wait; cat $o.$model.[ab] >> $o; done; done
(python3 $B/turns/sum.py $B/turns/m743-lite.txt; python3 $B/turns/sum.py $B/turns/m743-json.txt) | grep launches | tee $S/mj/two.txt
