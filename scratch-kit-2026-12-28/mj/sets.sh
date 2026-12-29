#!/usr/bin/env bash
# sets.sh <classes> <tag> <jvms>: every hand-written model set on a build, into fin/<set>.<tag>.txt
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; W=$S/mj; export T=$S/unit/tq6; c=$1; t=$2
job() { case $1 in h15.*) p=${1#h15.}; bash $W/data.sh $c $(cat $W/h15.part.$p) > $W/fin/h15.$t.$p.txt 2>&1;;
  hand10) SHOW=1 bash $W/data.sh $c $W/hand10/*.pure > $W/fin/h10d.$t.txt 2>&1;;
  *) bash $W/data.sh $c $W/$1/*.pure > $W/fin/${1/hand/h}.$t.txt 2>&1;; esac; echo "$1 done $(date +%H:%M:%S)"; }
export -f job; export S W c t
printf '%s\n' h15.aa h15.ab h15.ac h15.ad hand13 hand11 hand10 hand6 hand7 hand8 | xargs -P $3 -I{} bash -c 'job {}'
