import json, sys, collections
p = json.load(open(sys.argv[1]))
q = p['query']; s = p['system']
print("total_time %.2f s; rows between operators %d; bytes between operators %.1f GB; peak buffer %.2f GB; allocated %.1f GB; blocked thread time %.2f s"
      % (q['total_time'], q['total_intermediate_rows'], q['total_intermediate_size_bytes'] / 1e9, s['peak_buffer_memory'] / 1e9,
         s['total_memory_allocated'] / 1e9, s['blocked_thread_time']))
print({k: (v if not isinstance(v, str) else v[:60]) for k, v in p['optimizer'].items()} if isinstance(p.get('optimizer'), dict) else p.get('optimizer'))
print("planner", p.get('planner'), "physical_planner", p.get('physical_planner'))
by = collections.Counter(); rows = collections.Counter(); n = collections.Counter()
cte = collections.Counter()
recs = []
def walk(node, path):
    t = node.get('type') or node.get('name')
    tm = node.get('timing', 0.0) or 0.0
    by[t] += tm; rows[t] += node.get('intermediate_rows', 0) or 0; n[t] += 1
    ei = node.get('extra_info') or {}
    name = ei.get('CTE Name') or ei.get('Table Index')
    if t in ('RECURSIVE_CTE', 'CTE', 'RECURSIVE_KEY_CTE', 'RECURSIVE_CTE_SCAN'):
        recs.append((t, ei.get('CTE Name'), tm, node.get('intermediate_rows')))
    p2 = path
    if t in ('RECURSIVE_CTE', 'CTE'):
        p2 = path + [(t, ei.get('CTE Name'))]
    for (pt, pn) in p2:
        cte[(pt, pn)] += tm
    for ch in node.get('children', []):
        walk(ch, p2)
for top in p['operator']:
    walk(top, [])
tot = sum(by.values())
print("operator time summed %.2f s (each operator's time, summed over its threads)" % tot)
for t, v in by.most_common(16):
    print("  %-26s %7.2f s %5.1f%%  rows %12d  nodes %d" % (t, v, 100 * v / tot, rows[t], n[t]))
print("CTE nodes (type, name, own time, rows):")
for r in recs:
    print("  ", r)
print("time under each CTE / recursive CTE (inclusive):")
for k, v in sorted(cte.items(), key=lambda kv: -kv[1])[:20]:
    print("  %-40s %7.2f s" % (k, v))
