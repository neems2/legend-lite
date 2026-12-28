# gen.py <classes> <sets a class> <table|model> <out>: classes in a ring, two associations each, mapped by table joins or by model joins
import sys
n,k,form,out=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3],sys.argv[4]
P=8; L=[]; w=L.append
links=[(i,(i+d)%n,t) for i in range(n) for d,t in ((1,'a'),(7,'b'))]
w('###Pure')
for i in range(n):
    w(f'Class m::C{i}\n{{\n  id: Integer[1];\n  fka: Integer[1];\n  fkb: Integer[1];'+''.join(f'\n  p{j}: {"String" if j%2 else "Integer"}[0..1];' for j in range(P))+'\n}')
for i,j,t in links: w(f'Association m::A{i}{t}\n{{\n  next{t}: m::C{j}[0..1];\n  prev{t}: m::C{i}[*];\n}}')
w('###Relational\nDatabase m::DB\n(')
for i in range(n): w(f'  Table T{i} (ID INTEGER PRIMARY KEY, FKA INTEGER, FKB INTEGER'+''.join(f', P{j} {"VARCHAR(50)" if j%2 else "INTEGER"}' for j in range(P))+')')
if form=='table':
    for i,j,t in links: w(f'  Join J{i}{t}(T{i}.FK{t.upper()} = T{j}.ID)')
w(')\n###Mapping\nMapping m::M\n(')
for i in range(n):
    for s in range(k):
        w(f'  {"*" if s==0 else ""}m::C{i}[c{i}_{s}]: Relational\n  {{'+(f'\n    ~filter' if False else '')+f'\n    ~mainTable [m::DB]T{i}\n    id: [m::DB]T{i}.ID,\n    fka: [m::DB]T{i}.FKA,\n    fkb: [m::DB]T{i}.FKB,'+','.join(f'\n    p{j}: [m::DB]T{i}.P{j}' for j in range(P))+'\n  }')
for i,j,t in links:
    if form=='table': w(f'  m::A{i}{t}: Relational\n  {{\n    AssociationMapping\n    (\n      next{t}[c{i}_0, c{j}_0]: [m::DB]@J{i}{t},\n      prev{t}[c{j}_0, c{i}_0]: [m::DB]@J{i}{t}\n    )\n  }}')
    else: w(f'  *m::A{i}{t}: ModelJoin\n  {{\n    {{next{t}: m::C{j}[1], prev{t}: m::C{i}[1]|$next{t}.id == $prev{t}.fk{t}}}\n  }}')
w(')'); open(out,'w').write('\n'.join(L)+'\n')
