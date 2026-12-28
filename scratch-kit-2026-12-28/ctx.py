import json, sys, collections, glob, os
p = '/root/.claude/projects/-home-user-legend-lite/16fe650c-acb0-5e50-9b17-98ebaf4a48e5.jsonl'
print('log size MB', round(os.path.getsize(p) / 1e6, 1))
bounds = []; tools = {}; seg = collections.defaultdict(lambda: collections.Counter()); cnt = collections.defaultdict(lambda: collections.Counter())
n = 0; maxctx = collections.Counter(); first = {}; last = {}; firstctx = {}
text = collections.Counter(); summ = {}
for line in open(p, errors='replace'):
    try: e = json.loads(line)
    except Exception: continue
    t = e.get('timestamp')
    if e.get('type') == 'system' and e.get('subtype') == 'compact_boundary':
        n += 1; bounds.append((t, (e.get('compactMetadata') or {}).get('trigger'), (e.get('compactMetadata') or {}).get('preTokens')))
    if t: first.setdefault(n, t); last[n] = t
    m = e.get('message') or {}
    c = m.get('content')
    if e.get('isCompactSummary'):
        summ[n] = len(c) if isinstance(c, str) else sum(len(json.dumps(x)) for x in c or [])
        continue
    if e.get('type') == 'assistant':
        u = m.get('usage') or {}
        tot = (u.get('input_tokens') or 0) + (u.get('cache_read_input_tokens') or 0) + (u.get('cache_creation_input_tokens') or 0)
        if tot: firstctx.setdefault(n, tot)
        maxctx[n] = max(maxctx[n], tot)
        for x in c or []:
            if isinstance(x, dict) and x.get('type') == 'tool_use':
                tools[x['id']] = (x['name'], x.get('input') or {}); seg[n]['my calls'] += len(json.dumps(x.get('input') or {}))
            elif isinstance(x, dict) and x.get('type') == 'text': seg[n]['my words'] += len(x.get('text') or '')
    elif e.get('type') == 'user' and isinstance(c, list):
        for x in c:
            if isinstance(x, dict) and x.get('type') == 'tool_result':
                name, inp = tools.get(x.get('tool_use_id'), ('?', {}))
                r = x.get('content'); size = len(r) if isinstance(r, str) else sum(len(y.get('text') or '') for y in r or [] if isinstance(y, dict))
                k = 'read: ' + name
                if name == 'Bash':
                    cmd = inp.get('command', '')
                    k = 'Bash, source files read' if ('.java' in cmd or 'normalizer' in cmd) and ('sed -n' in cmd or 'cat ' in cmd or 'grep' in cmd) else 'Bash, the rest'
                seg[n][k] += size; cnt[n][k] += 1
print('compactions', len(bounds))
for i, b in enumerate(bounds): print(i + 1, b)
for i in range(max(0, n - 7), n + 1):
    print(f'--- window {i}: {first.get(i)} to {last.get(i)}; tokens at start {firstctx.get(i)}, most {maxctx[i]}; summary chars {summ.get(i)}')
    for k, v in seg[i].most_common(6): print(f'     {k}: {v} chars, {cnt[i][k]} results')
