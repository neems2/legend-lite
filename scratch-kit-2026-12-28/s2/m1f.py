p='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/docs/DIFFERENCES_FROM_LEGEND_ENGINE.md'
s=open(p,encoding='utf-8').read()
a="""  a class mapping's rows (its filter, its grouping, its main table, what `~distinct` tells them apart by) it refuses
  every query on the class.
"""
assert s.count(a)==1
s=s.replace(a,"""  a class mapping's rows (its filter, its grouping, a join a line takes under that grouping, its main table, what
  `~distinct` tells them apart by, a model-to-model explosion) it refuses every query on the class.
""")
open(p,'w',encoding='utf-8').write(s)
