# instr.py <src root>: puts the clock's sections into the copied sources (never the repository's)
import re,sys,os
R=sys.argv[1]+'/core/src/main/java/com/legend/'
os.makedirs(R+'base',exist_ok=True)
open(R+'base/Clk.java','w').write('''package com.legend.base;
public final class Clk {
    public static boolean on; static final String[] names = new String[600]; static int count; static final long[] own = new long[600], n = new long[600];
    static final int[] st = new int[1 << 16]; static int d; static long last;
    public static synchronized int id(String s) { for (int i = 0; i < count; i++) if (names[i].equals(s)) return i; names[count] = s; return count++; }
    public static void in(int k) { if (!on) return; long now = System.nanoTime(); if (d > 0) own[st[d - 1]] += now - last; st[d++] = k; n[k]++; last = now; }
    public static void out() { if (!on || d == 0) return; long now = System.nanoTime(); own[st[--d]] += now - last; last = now; }
    public static void print(int runs) { long all = 0; for (int i = 0; i < count; i++) all += own[i]; System.out.printf("%.1f ms a check in all sections%n", all / 1e6 / runs);
        java.util.stream.IntStream.range(0, count).boxed().sorted((x, y) -> Long.compare(own[y], own[x])).limit(Integer.getInteger("top", 45)).forEach(i -> { if (n[i] > 0) System.out.printf("%7.2f ms %8d x %7.0f ns  %s%n", own[i] / 1e6 / runs, n[i] / runs, (double) own[i] / n[i], names[i]); }); }
}
''')
def put(f, pick, prefix):
    p=R+f; L=open(p).read().split('\n'); out=[]; i=0; k=0; ids=[]
    while i<len(L):
        l=L[i]
        m=re.match(r'    (?:(?:public|private|protected|static|final|synchronized) )*(?:<[^>]*> )?[\w.@<>\[\], ?]+ (\w+)\(',l) if not l.strip().startswith(('return','new ','//','*','@')) and l.startswith('    ') and not l.startswith('     ') else None
        if m and ' record ' not in l and pick(m[1],l):
            j=i
            while not L[j].rstrip().endswith(('{',';')): j+=1
            if L[j].rstrip().endswith('{'):
                e=j+1
                while L[e]!='    }': e+=1
                name=prefix+m[1]; k+=1; v=f'CLK_{k}'
                ids.append(f'    private static final int {v} = com.legend.base.Clk.id("{name}");')
                out+=L[i:j+1]+[f'        com.legend.base.Clk.in({v}); try {{']+L[j+1:e]+['        } finally { com.legend.base.Clk.out(); }','    }']; i=e+1; continue
        out.append(l); i+=1
    s='\n'.join(out)
    c=re.search(r'\n(?:public |final |abstract |sealed )*class \w+[^{]*\{',s); s=s[:c.end()]+'\n'+'\n'.join(ids)+s[c.end():]
    open(p,'w').write(s); print(f,k,'sections')
ANY=lambda n,l: True
put('compiler/spec/BodyBuilder.java', lambda n,l: ' static ' not in l and n not in ('each','rowOf','against','columns','listed','over','line','holds','primitive'), 'b.')
put('compiler/spec/NewChecker.java', lambda n,l: n in ('of','bind','made','conforming','requireClass'), 'New.')
put('compiler/spec/SpecCompiler.java', lambda n,l: n in ('check','written'), 'Spec.')
put('normalizer/RelOpTranslator.java', lambda n,l: n in ('translate','columnRead','value','truth'), 'relop.')
put('normalizer/SetWalk.java', lambda n,l: n in ('run','lines','bound','value','filter','structural','embedded','grouped','inherited','navigation','passes'), 'walk.')
put('normalizer/JoinChainEmission.java', lambda n,l: n in ('walkChain','routes'), 'chain.')
put('normalizer/MappingNormalizer.java', lambda n,l: n in ('synthRelational','walkOf','applyDistinct','decode','line','declaredValue','synthM2M'), 'norm.')
put('normalizer/UnionSynthesis.java', lambda n,l: n in ('synthUnion','synthInheritance','stackBody'), 'union.')
put('normalizer/GroupBySynthesis.java', lambda n,l: n in ('applyGroupBy',), 'group.')
put("normalizer/Pipeline.java", lambda n,l: n in ("over","reading","next","keep","slotAfter"), "pipe.")
# the kinds of sets that extend another
p=R+'normalizer/MappingNormalizer.java'; s=open(p).read()
a='        ResolvedSet resolved = resolvedOf(md, rcm);\n        StoreRelation main = resolved.main();\n'
assert s.count(a)==1
s=s.replace(a,a+'''        if (rcm.extendsSetId() != null && md.set(rcm.extendsSetId()) instanceof ClassMapping.Relational up && md.resolved(up) instanceof ResolvedSet par) {
            int own = 0, joins = 0, same = 0, plain = 0; var mine = rcm.propertyMappings(); java.util.Set<Object> his = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()); his.addAll(up.propertyMappings());
            for (int i = 0; i < mine.size(); i++) { if (his.contains(mine.get(i))) { same++; } else { own++; if (mine.get(i) instanceof PropertyMapping.Join || mine.get(i) instanceof PropertyMapping.JoinTerminalColumn) joins++; } }
            com.legend.base.Clk.count("a child " + (resolved.readsAs(par) ? "that reads as its parent" : !StoreRelation.alike(main, par.main()) ? "over another table" : own == 0 ? "of its parent's lines that reads otherwise" : "with lines of its own" + (joins > 0 ? ", some joins" : ""))
                    + (rcm.filter() == null ? ", no filter" : rcm.filter() == up.filter() ? ", its parent's filter" : ", its own filter") + (up.filter() == null ? "" : " (the parent has one)") + (main != null && main.view() != null ? ", over a view" : "") + (rcm.distinct() ? ", distinct" : "") + (rcm.groupBy().isEmpty() ? "" : ", grouped")
                    + (rcm.className().equals(up.className()) ? ", of its class" : ", of another class"), same, own);
        } else com.legend.base.Clk.count(rcm.extendsSetId() != null ? "a child whose parent is not at hand" : "a set of its own", rcm.propertyMappings().size(), 0);
''')
open(p,'w').write(s)
p=R+'base/Clk.java'; s=open(p).read()
s=s.replace('''    public static void print(int runs) {''','''    static final java.util.TreeMap<String, long[]> counts = new java.util.TreeMap<>();
    public static void count(String what, long a, long b) { if (!on) return; long[] c = counts.computeIfAbsent(what, k -> new long[3]); c[0]++; c[1] += a; c[2] += b; }
    public static void print(int runs) { counts.forEach((k, v) -> System.out.printf("%6d %7d inherited or all %6d own  %s%n", v[0] / runs, v[1] / runs, v[2] / runs, k));''')
open(p,'w').write(s)

# what a child takes of its parent
p=R+'normalizer/SetWalk.java'; s=open(p).read()
a="""            BodyBuilder.Field field = into == null ? null : inherited(pm, i, into.pipeline());
"""
if a in s:
    s=s.replace(a,a+"""            if (rcm.extendsSetId() != null && into != null) com.legend.base.Clk.count(field != null ? "= a line taken" : parent == null ? "= a line written: no parent" : !into.pipeline().madeAlike() ? "= a line written: rows made otherwise" : parent.rcm.propertyMappings().indexOf(pm) < 0 ? "= a line written: its own" : makesAnInstance(pm, tree.lines().get(i)) ? "= a line written: makes an instance" : "= a line written: property or parent's refusal", 1, 0);
""")
    open(p,'w').write(s)
    p=R+'normalizer/Pipeline.java'; s=open(p).read()
    a="""        made.add(next);
"""
    assert s.count(a)==1
    s=s.replace(a,a+"""        com.legend.base.Clk.count(like != null ? "~ rows taken" : "~ rows made", 1, 0);
""")
    open(p,'w').write(s)
