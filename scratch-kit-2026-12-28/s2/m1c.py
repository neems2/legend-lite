import re
R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/'
p=R+'test/resources/worked-answers/mapped-unsupported.txt'; s=open(p,encoding='utf-8').read()
def r(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:80]); s=s.replace(a,b)
r("  Join OddFirm (chr(PERSON.CODE) = FIRM.LEGAL)\n","  Join OddFirm (chr(PERSON.CODE) = FIRM.LEGAL)\n  Join Above (PERSON.CODE < FIRM.CODE)\n")
i=s.index("// a grouped set's lines join under its grouping"); j=s.index("Mapping g::Distinct (",i)
def dept(name,line): return "Mapping g::%s ( *g::Dept: Relational { ~groupBy([g::DB]PERSON.DEPT) ~mainTable [g::DB]PERSON dept: [g::DB]PERSON.DEPT, total: sum([g::DB]PERSON.CODE), %s } )\n"%(name,line)
kinds=[("GroupedJoined","odd: max([g::DB]@Above | FIRM.LEGAL)"),("GroupedJoinedOdd","odd: max(chr([g::DB]@Above | FIRM.CODE))"),
 ("GroupedOddJoined","odd: max([g::DB]@OddFirm | FIRM.LEGAL)"),("GroupedJoinedBlock","firm ( mark: max([g::DB]@Above | FIRM.LEGAL) )")]
s=s[:i]+"// a grouped set's lines join under its grouping: each person meets two firms, and every aggregate counts them twice\n"+"".join(dept(*k) for k in kinds)+s[j:]
open(p,'w',encoding='utf-8').write(s)
