# the models of hand15: each a way to write the same keys, asked the plain model's queries
import os
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/'; os.makedirs(W+'hand15',exist_ok=True)
def queries(d): s=open(W+d+'/mj-0plain.pure').read(); return s[s.index('//? '):]
qs=queries('hand14')+queries('hand13')
PF='fk: [m::DB] P1.K1'; FF='id: [m::DB] F1.K1'
def out(name, subs=(), rel='', cls='', sets='', cond=None, lines=None):
    for kind in ('mj','xs'):
        s=open(W+f'hand14/{kind}-0plain.pure').read(); s=s[:s.index('//? ')]
        def put(a,b):
            nonlocal s
            assert a in s,(name,kind,a); s=s.replace(a,b)
        for a,b in subs: put(a,b)
        put('Join JP (',rel+' Join JP ('); put('Association m::A {',cls+'Association m::A {'); put('  *m::Z[z1]',sets+'  *m::Z[z1]')
        if cond:
            a,b=cond
            if kind=='mj': put('$staff.fk == $firm.id',f'$staff.{a} == $firm.{b}')
            else: put('$this.fk == $that.id',f'$this.{a} == $that.{b}'); put('$this.id == $that.fk',f'$this.{b} == $that.{a}')
        if lines and kind=='xs': put('m::A: XStore { firm[p1, f1]: $this.fk == $that.id, staff[f1, p1]: $this.id == $that.fk }',
            'm::A: XStore { '+', '.join([f'firm[{p}, {f}]: $this.fk == $that.id' for p in lines[0] for f in lines[1]]+[f'staff[{f}, {p}]: $this.id == $that.fk' for p in lines[0] for f in lines[1]])+' }')
        open(W+f'hand15/{kind}-{name}.pure','w').write(s+qs)
out('0plain')
C='Class m::C { code: Integer[0..1]; }\n'; D='Class m::D { code: Integer[0..1]; }\n'
CS='  *m::C[c1]: Relational { ~mainTable [m::DB] PC  code: [m::DB] PC.CODE }\n'; DS='  *m::D[d1]: Relational { ~mainTable [m::DB] FC  code: [m::DB] FC.CODE }\n'
bp=('zk: Integer[0..1]; age','zk: Integer[0..1]; badge: m::C[0..1]; age'); bf=('id: Integer[0..1]; }\nClass m::Z','id: Integer[0..1]; tag: m::D[0..1]; }\nClass m::Z')
lp=(PF,PF+', badge: [m::DB] @JP'); lf=(FF,FF+', tag: [m::DB] @JF')
out('nav-owner',[bp,lp],cls=C,sets=CS,cond=('badge.code','id'))
out('nav-target',[bf,lf],cls=D,sets=DS,cond=('fk','tag.code'))
out('nav-both',[bp,lp,bf,lf],cls=C+D,sets=CS+DS,cond=('badge.code','tag.code'))
pd='Table PD (ID INTEGER PRIMARY KEY, CODE INTEGER) Join JPP (PC.ID = PD.ID)'; fd='Table FD (ID INTEGER PRIMARY KEY, CODE INTEGER) Join JFF (FC.ID = FD.ID)'
jp=(PF,'fk: [m::DB] @JP | PC.CODE'); jf=(FF,'id: [m::DB] @JF | FC.CODE')
out('chain-both',[(PF,'fk: [m::DB] @JP > @JPP | PD.CODE'),(FF,'id: [m::DB] @JF > @JFF | FD.CODE')],rel=pd+' '+fd)
out('chain-and-one',[(PF,'fk: [m::DB] plus(@JP > @JPP | PD.CODE, minus(@JP | PC.CODE, @JP | PC.CODE))'),jf],rel=pd)
out('own-key',[(PF,PF+', +k: Integer[0..1]: [m::DB] @JP | PC.CODE'),(FF,FF+', +k: Integer[0..1]: [m::DB] @JF | FC.CODE')],cond=('k','k'))
out('distinct',[('~mainTable [m::DB] P1','~distinct ~mainTable [m::DB] P1'),('~mainTable [m::DB] F1','~distinct ~mainTable [m::DB] F1'),jp,jf])
out('filter',[('*m::P[p1]: Relational { ~mainTable','*m::P[p1]: Relational { ~filter [m::DB] @JP | [m::DB] hasCode ~mainTable'),jp,jf],rel='Filter hasCode (PC.ID > 0)')
U="Filter pa (P1.ID < 3) Filter pb (P1.ID >= 3) Filter fa (F1.ID < 2) Filter fb (F1.ID >= 2)"
P1='*m::P[p1]: Relational { ~mainTable [m::DB] P1  n: [m::DB] P1.N1, fk: [m::DB] P1.K1, zk: [m::DB] P1.Z1 }'
F1='*m::F[f1]: Relational { ~mainTable [m::DB] F1  n: [m::DB] F1.N1, id: [m::DB] F1.K1 }'
def pset(i,flt,key): return f'm::P[{i}]: Relational {{ ~filter [m::DB] {flt} ~mainTable [m::DB] P1  n: [m::DB] P1.N1, fk: [m::DB] {key}, zk: [m::DB] P1.Z1 }}'
def fset(i,flt,key): return f'm::F[{i}]: Relational {{ ~filter [m::DB] {flt} ~mainTable [m::DB] F1  n: [m::DB] F1.N1, id: [m::DB] {key} }}'
UP=(P1,'*m::P: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(p1, p2) }\n  '+pset('p1','pa','@JP | PC.CODE')+'\n  '+pset('p2','pb','P1.K1'))
UPP=(P1,'*m::P: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(p1, p2) }\n  '+pset('p1','pa','P1.K1')+'\n  '+pset('p2','pb','P1.K1'))
UF=(F1,'*m::F: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(f1, f2) }\n  '+fset('f1','fa','@JF | FC.CODE')+'\n  '+fset('f2','fb','F1.K1'))
UFF=(F1,'*m::F: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(f1, f2) }\n  '+fset('f1','fa','F1.K1')+'\n  '+fset('f2','fb','F1.K1'))
def zone(p): return ('zone','people')
out('u-owner-plain',[UPP],rel=U,lines=(['p1','p2'],['f1']))
out('u-owner',[UP],rel=U,lines=(['p1','p2'],['f1']))
out('u-target-plain',[UFF],rel=U,lines=(['p1'],['f1','f2']))
out('u-target',[UF],rel=U,lines=(['p1'],['f1','f2']))
out('u-both-plain',[UPP,UFF],rel=U,lines=(['p1','p2'],['f1','f2']))
out('u-both',[UP,UF],rel=U,lines=(['p1','p2'],['f1','f2']))
out('clash',[('K1 INTEGER, Z1 INTEGER) Table F1','K1 INTEGER, Z1 INTEGER, JP_CODE INTEGER) Table F1'),jp])
out('expression',[(PF,'fk: [m::DB] plus(@JP | PC.CODE, 0)'),(FF,'id: [m::DB] plus(@JF | FC.CODE, F1.K1, minus(0, F1.K1))')])
out('hop',[('zk: [m::DB] P1.Z1','zk: [m::DB] @JP | PC.CODE')],cond=('zone.id','id'))
out('hop-plain',cond=('zone.id','id'))
