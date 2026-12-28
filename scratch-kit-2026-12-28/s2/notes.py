import json,sys
src='/root/.claude/projects/-home-user-legend-lite/16fe650c-acb0-5e50-9b17-98ebaf4a48e5.jsonl'
best=None
for line in open(src,encoding='utf-8'):
    if 'This session is being continued from a previous conversation' not in line: continue
    try: o=json.loads(line)
    except Exception: continue
    m=o.get('message') or {}
    c=m.get('content')
    texts=[c] if isinstance(c,str) else [p.get('text','') for p in c or [] if isinstance(p,dict) and p.get('type')=='text']
    for t in texts:
        if t.lstrip().startswith('This session is being continued') or '\nSummary:\n' in t[:3000]: best=t
print(len(best or ''))
if best:
    i=best.index('Summary:'); open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/summary.txt','w',encoding='utf-8').write(best[i+len('Summary:'):].strip()+'\n')
