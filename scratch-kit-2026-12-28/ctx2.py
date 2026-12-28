import json, re, collections
p = '/root/.claude/projects/-home-user-legend-lite/16fe650c-acb0-5e50-9b17-98ebaf4a48e5.jsonl'
n = 0; tools = {}; files = collections.defaultdict(lambda: collections.Counter()); first = None; tot = collections.Counter(); start = {}; b = {}
for line in open(p, errors='replace'):
    try: e = json.loads(line)
    except Exception: continue
    if e.get('type') == 'system' and e.get('subtype') == 'compact_boundary': n += 1; b[n] = e.get('timestamp')
    if n < 58: continue
    m = e.get('message') or {}; c = m.get('content')
    if e.get('isCompactSummary') or not isinstance(c, list): continue
    for x in c:
        if not isinstance(x, dict): continue
        if x.get('type') == 'tool_use': tools[x['id']] = (x['name'], x.get('input') or {})
        elif x.get('type') == 'tool_result':
            name, inp = tools.get(x.get('tool_use_id'), ('?', {}))
            r = x.get('content'); size = len(r) if isinstance(r, str) else sum(len(y.get('text') or '') for y in r or [] if isinstance(y, dict))
            fs = set(re.findall(r'([A-Z][A-Za-z0-9]+\.java|PLAN\.md|HANDOVER\.md)', json.dumps(inp)))
            for f in fs: files[f][n] += size // max(1, len(fs))
rows = sorted(files.items(), key=lambda kv: -sum(kv[1].values()))[:12]
for f, k in rows: print(f"{f:28s} read in {len(k)} of {n - 57} windows, {sum(k.values())} chars in all")
import datetime as d
ts = [d.datetime.fromisoformat(b[i].replace('Z', '+00:00')) for i in range(58, n + 1)]
print([round((ts[i + 1] - ts[i]).total_seconds() / 60) for i in range(len(ts) - 1)], 'minutes between fills today')
