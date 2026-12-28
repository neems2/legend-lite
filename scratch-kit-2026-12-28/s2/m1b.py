R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/'
p=R+'main/java/com/legend/normalizer/SetWalk.java'; s=open(p,encoding='utf-8').read()
def r(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:80]); s=s.replace(a,b)
r("line -> navigates(line.expression());","line -> line.expression().navigatesJoin();",2)
a=s.index("    private static boolean navigates(RelationalOperation op) {"); b=s.index("        return false;\n    }\n",a)+len("        return false;\n    }\n")
s=s[:a].rstrip('\n')+'\n'+s[b:]
open(p,'w',encoding='utf-8').write(s)
p=R+'test/resources/worked-answers/mapped-unsupported.txt'; s=open(p,encoding='utf-8').read()
one="Mapping g::GroupedByOne ("
i=s.index(one); j=s.index("\n",i)+1
def dept(name,line): return "Mapping g::%s ( *g::Dept: Relational { ~groupBy([g::DB]FIRM.LEGAL) ~mainTable [g::DB]FIRM dept: [g::DB]FIRM.LEGAL, total: sum([g::DB]FIRM.CODE), %s } )\n"%(name,line)
kinds=[("GroupedJoined","odd: max([g::DB]@PersonFirm | PERSON.NAME)"),("GroupedJoinedOdd","odd: max(chr([g::DB]@PersonFirm | PERSON.CODE))"),
 ("GroupedOddJoined","odd: max([g::DB]@OddFirm | PERSON.NAME)"),("GroupedJoinedBlock","firm ( mark: max([g::DB]@PersonFirm | PERSON.NAME) )")]
s=s[:j]+"// a grouped set's lines join under its grouping: two people make firm Acme's one row two, for every aggregate\n"+"".join(dept(*k) for k in kinds)+s[j:]
rt="Runtime rt::GroupedByOne {"; i=s.index(rt); j=s.index("\n",i)+1
s=s[:j]+"".join("Runtime rt::%s { mappings: [ g::%s ]; connections: [ g::DB: [ c: g::C ] ]; }\n"%(k[0],k[0]) for k in kinds)+s[j:]
s=s.rstrip('\n')+'\n'
for k,_ in kinds: s+="@@q kinds %s_total rt::%s\ng::Dept.all()->project([x|$x.dept,x|$x.total],['d','t'])\n@@a\n[?]\n"%(k,k)
s=s.replace("(its filter, its grouping, what\n`~distinct` compares)","(its filter, its grouping, the\njoins under it, what `~distinct` compares)")
open(p,'w',encoding='utf-8').write(s)
# a probe, not kept: an aggregate in a set with no grouping
a=s.index("@@model kinds"); b=s.index("Mapping g::Plain\n"); 
t=s[:s.index("@@seed kinds")]+s[s.index("@@seed kinds"):b]
t+='''Mapping g::T1 ( *g::Dept: Relational { ~mainTable [g::DB]PERSON dept: [g::DB]PERSON.DEPT, total: sum([g::DB]PERSON.CODE) } )
Mapping g::T2 ( *g::Dept: Relational { ~mainTable [g::DB]PERSON dept: [g::DB]PERSON.DEPT, total: [g::DB]PERSON.CODE, odd: max(chr([g::DB]PERSON.CODE)) } )
Mapping g::T3 ( *g::Dept: Relational { ~mainTable [g::DB]PERSON dept: [g::DB]PERSON.DEPT, total: [g::DB]PERSON.CODE, odd: max([g::DB]PERSON.NAME) } )
'''
k=s.index("###Connection"); t+=s[k:s.index("Runtime rt::Plain")]
for n in ("T1","T2","T3"): t+="Runtime rt::%s { mappings: [ g::%s ]; connections: [ g::DB: [ c: g::C ] ]; }\n"%(n,n)
for n in ("T1","T2","T3"):
  for q,e in (("dept","x|$x.dept"),("total","x|$x.total")): t+="@@q kinds %s_%s rt::%s\ng::Dept.all()->project([%s],['v'])\n@@a\n[?]\n"%(n,q,n,e)
open(R+'test/resources/worked-answers/tmp-probe.txt','w',encoding='utf-8').write(t)
