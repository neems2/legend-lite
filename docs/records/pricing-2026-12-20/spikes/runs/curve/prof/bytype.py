import json, sys, collections
p = json.load(open(sys.argv[1])); want = sys.argv[2]
by = collections.Counter()
def walk(node, region):
    t = node.get('type') or node.get('name'); ei = node.get('extra_info') or {}; ch = node.get('children', [])
    if region == want: by[t] += node.get('timing', 0) or 0
    if t == 'CTE' and len(ch) == 2:
        walk(ch[0], ei.get('CTE Name') + ' (definition)'); walk(ch[1], region)
    else:
        for c in ch: walk(c, region)
for top in p['operator']: walk(top, 'final select')
print(want, {k: round(v, 2) for k, v in by.most_common(6)})
