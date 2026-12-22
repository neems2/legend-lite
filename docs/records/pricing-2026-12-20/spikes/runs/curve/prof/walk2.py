import json, sys, collections
p = json.load(open(sys.argv[1]))
own = collections.Counter(); rows = collections.Counter(); joins = collections.defaultdict(list)
walk_no = [0]
def walk(node, region):
    t = node.get('type') or node.get('name')
    tm = node.get('timing', 0.0) or 0.0
    own[region] += tm
    if t == 'HASH_JOIN':
        joins[region].append((round(tm, 2), node.get('intermediate_rows'), node.get('extra_info', {}).get('Conditions'),
                              node.get('extra_info', {}).get('Estimated Cardinality')))
    ei = node.get('extra_info') or {}
    ch = node.get('children', [])
    if t == 'CTE' and len(ch) == 2:
        walk(ch[0], ei.get('CTE Name') + ' (definition)')
        walk(ch[1], region)
    elif t == 'RECURSIVE_CTE' and len(ch) == 2:
        walk_no[0] += 1
        w = 'recursion %d' % walk_no[0]
        walk(ch[0], w + ' seed')
        walk(ch[1], w + ' step')
    else:
        for c in ch:
            walk(c, region)
for top in p['operator']:
    walk(top, 'final select')
tot = sum(own.values())
print("operator time %.2f s summed over threads" % tot)
for r, v in own.most_common(25):
    print("  %-36s %6.2f s %5.1f%%" % (r, v, 100 * v / tot))
for r in ('recursion 1 step', 'recursion 2 step'):
    print(r, "hash joins (own time s, rows out, conditions):")
    for j in joins[r]:
        print("   ", j)
