# genr.py <classes> <sets a class> <out>: the ring of gen.py, its sets over relation functions, its joins on keys the mapping declares
import sys
n,k,out=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3]
P=8; L=[]; w=L.append
links=[(i,(i+d)%n,t) for i in range(n) for d,t in ((1,'a'),(7,'b'))]
w('###Pure')
for i in range(n):
    w(f'Class m::C{i}\n{{\n  id: Integer[1];'+''.join(f'\n  p{j}: {"String" if j%2 else "Integer"}[0..1];' for j in range(P))+'\n}')
    w(f'function m::rows{i}(): meta::pure::metamodel::relation::Relation<Any>[1]\n{{\n  #>{{m::DB.T{i}}}#\n}}')
for i,j,t in links: w(f'Association m::A{i}{t}\n{{\n  next{t}: m::C{j}[0..1];\n  prev{t}: m::C{i}[*];\n}}')
w('###Relational\nDatabase m::DB\n(')
for i in range(n): w(f'  Table T{i} (ID INTEGER PRIMARY KEY, FKA INTEGER, FKB INTEGER'+''.join(f', P{j} {"VARCHAR(50)" if j%2 else "INTEGER"}' for j in range(P))+')')
w(')\n###Mapping\nMapping m::M\n(')
for i in range(n):
    for s in range(k):
        w(f'  {"*" if s==0 else ""}m::C{i}[c{i}_{s}]: Relation\n  {{\n    ~func m::rows{i}():Relation<Any>[1]\n    id: ID,\n    +fka: Integer[1]: FKA,\n    +fkb: Integer[1]: FKB'+''.join(f',\n    p{j}: P{j}' for j in range(P))+'\n  }')
for i,j,t in links:
    w(f'  *m::A{i}{t}: ModelJoin\n  {{\n    {{next{t}: m::C{j}[1], prev{t}: m::C{i}[1]|$next{t}.id == $prev{t}.fk{t}}}\n  }}')
w(')'); open(out,'w').write('\n'.join(L)+'\n')
