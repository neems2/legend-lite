W='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/'
def e(path,*rs):
    s=open(W+path,encoding='utf-8').read()
    for a,b in rs:
        assert s.count(a)==1,(path,s.count(a),a[:90]); s=s.replace(a,b)
    open(W+path,'w',encoding='utf-8').write(s)
chr_=" (engine dynafunction 'chr' is not supported by this platform yet (DynaFn.CHR; the engine's dialects that register it: docs/engine-dynafunctions.tsv))"
no="!! MappingResolutionException: class 'g::Dept' is not mapped in mapping 'g::%s'"
q="@@q kinds %s_total rt::%s\ng::Dept.all()->project([x|$x.dept,x|$x.total],['d','t'])\n@@a\n"
def a(k,t): return (q%(k,k)+"[?]\n", q%(k,k)+t+"\n")
e('core/src/test/resources/worked-answers/mapped-unsupported.txt', a("GroupedJoined","[A, 262]\n[B, 134]"),
  a("GroupedJoinedOdd",no%"GroupedJoinedOdd"+chr_), a("GroupedOddJoined",no%"GroupedOddJoined"+chr_),
  a("GroupedJoinedBlock",no%"GroupedJoinedBlock"+" (PropertyMapping 'Embedded' for property 'firm' is not supported under ~groupBy (only a column, an expression, a join's column, an enumeration of one, and an aggregate are). Mapping=g::GroupedJoinedBlock)"))
e('docs/designs/2026-12-23-mapping-compile.md',("""for the same reason, and one that does not is answered. What lite cannot write of a set's rows, its filter, its
grouping, its main table, what `~distinct` tells them apart by or a model-to-model explosion (`property*`, an instance
for each of its values), still refuses every query on the class, for the same reason as before.""","""for the same reason, and one that does not is answered. What lite cannot write of a set's rows, its filter, its
grouping, a join a line takes under that grouping (every aggregate is of the rows it makes), its main table, what
`~distinct` tells them apart by or a model-to-model explosion (`property*`, an instance for each of its values), still
refuses every query on the class, for the same reason as before."""))
e('docs/register/S1.md',("(its filter, its grouping, its main table, what `~distinct` tells them apart by, a model-to-model explosion) refuses the class as before","(its filter, its grouping, a join a line takes under that grouping, its main table, what `~distinct` tells them apart by, a model-to-model explosion) refuses the class as before"))
