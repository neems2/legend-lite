#!/usr/bin/env bash
# cifail.sh <commit>: waits for a commit's CI, then names each failing test, read from the kept test.xml of its shard
S=/tmp/claude-0/s/042001204567/scratchpad/s6; R=repos/neems2/legend-lite; c="$R/commits/$1/check-runs?per_page=100"
for i in $(seq 1 40); do [ "$(gh api "$R/actions/runs?head_sha=$1&per_page=20" --jq '.workflow_runs[]|select(.name=="gates")|.status' | head -1)" = completed ] && break; sleep 60; done
gh api "$c" --jq '[.check_runs[]|.conclusion//.status]|group_by(.)|map("\(.[0]) \(length)")|join(", ")'
gh api "$c" --jq '.check_runs[]|select(.conclusion=="failure")|"\(.name) \(.details_url)"' | cut -c1-200
run=$(gh api "$R/actions/runs?head_sha=$1&per_page=20" --jq '.workflow_runs[]|select(.name=="gates")|.id' | head -1)
A=$(for p in 1 2; do gh api "$R/actions/runs/$run/artifacts?per_page=100&page=$p" --jq '.artifacts[]|"\(.id) \(.name)"'; done)
for n in $(gh api "$c" --jq '.check_runs[]|select(.conclusion=="failure")|.name' | grep -o "shard-[0-9]*"); do id=$(echo "$A" | grep -E "lane-$n$" | head -1 | cut -d' ' -f1); d=$S/ci742/art-$n; rm -rf $d; mkdir -p $d; gh api $R/actions/artifacts/$id/zip > $d.zip && unzip -q -o $d.zip '*.xml' -d $d; rm -f $d.zip
python3 - $d <<'PY'
import sys,re,glob,xml.etree.ElementTree as E
for p in glob.glob(sys.argv[1]+'/**/test.xml',recursive=True):
    try: t=E.parse(p)
    except Exception as e: print(p[-80:],'unreadable'); continue
    for c in t.iter('testcase'):
        for f in list(c.findall('failure'))+list(c.findall('error')): print('##',c.get('classname','').split('.')[-1],c.get('name')[:120],'|',re.sub(r'\s+',' ',f.get('message') or f.text or '')[:420])
PY
rm -rf $d; done
