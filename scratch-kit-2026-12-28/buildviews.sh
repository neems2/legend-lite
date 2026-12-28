#!/usr/bin/env bash
# the builds of PR 707's timing: main (662's landing) and the branch's head
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench
$B/jvmbuild.sh m662 1dc56fe6c6
$B/jvmbuild.sh views claude/resolved-at-load-views-1798330000
$B/plain.sh m662 1dc56fe6c6 engine lite
$B/plain.sh views claude/resolved-at-load-views-1798330000 engine lite
echo built
