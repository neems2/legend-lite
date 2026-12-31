#!/bin/bash
# wait-for-ci.sh <full commit sha>: waits (an hour at most) until CI has given its verdict on that commit, the check `gates green`, and none of
# its checks runs. Then it says how many ended how, and names each failed one with its id. Exit 0: green. 1: red. 2: no verdict, as on a
# commit that is no pull request's head. A failed one's log: gh api repos/neems2/legend-lite/actions/jobs/<id>/logs
# Run it in the background. For a pull request that this session watches there is no need of it: an event comes. On a commit of `main` the
# list has the nightly's checks too, which may be red where `gates green` is not.
c=repos/neems2/legend-lite/commits/${1:?a full commit sha}/check-runs; all=$(mktemp); trap 'rm -f "$all"' EXIT
checks() {   # one line a check, all pages: GitHub gives 100 at a time, and a run with the clouds has more
  : > "$all"; for p in 1 2 3 4 5 6 7 8 9; do
    n=$(gh api "$c?per_page=100&page=$p" --jq '.check_runs[]|[(.conclusion // .status), .name, .id]|@tsv' | tee -a "$all" | wc -l); [ "$n" = 100 ] || break; done
}
for i in $(seq 1 120); do
  checks; running=$(grep -c -P '^(queued|in_progress|waiting|requested|pending)\t' "$all"); verdict=$(grep -P '\tgates green\t' "$all" | sort -t$'\t' -k3,3n | tail -n 1 | cut -f1)
  [ "$running" = 0 ] && [ -n "$verdict" ] && break
  [ ! -s "$all" ] && [ "$i" -ge "${TRIES_WITH_NO_CHECK:-10}" ] && { echo "no check at all on $1: is it a pull request's head?"; exit 2; }
  sleep 30
done
cut -f1 "$all" | sort | uniq -c | awk '{printf "%s %s  ", $2, $1} END {print ""}'; grep -P '^(failure|timed_out|cancelled|startup_failure)\t' "$all"
echo "gates green: ${verdict:-no verdict}"; [ -n "$verdict" ] || exit 2; [ "$verdict" = success ]
