import json, sys, collections
p = json.load(open(sys.argv[1])); want = sys.argv[2]
def walk(node, region, depth):
    t = node.get('type') or node.get('name')
    ei = node.get('extra_info') or {}
    ch = node.get('children', [])
    if region == want:
        print("%s%-14s %6.2f s rows %10s  %s" % ('  ' * depth, t, node.get('timing', 0), node.get('intermediate_rows'),
              str(ei.get('Conditions') or ei.get('Groups') or ei.get('CTE Name') or ei.get('Table') or '')[:110]))
    if t == 'CTE' and len(ch) == 2:
        walk(ch[0], ei.get('CTE Name') + ' (definition)', 0)
        walk(ch[1], region, depth + 1)
    else:
        for c in ch:
            walk(c, region, depth + 1)
for top in p['operator']:
    walk(top, 'final select', 0)
