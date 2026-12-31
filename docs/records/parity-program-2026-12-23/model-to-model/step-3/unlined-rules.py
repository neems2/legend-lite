# unlined-rules.py <folder>: rules that read a property their mapping leaves out, each a service; writes j.pure and args for tools/engine-runner:testable
import json, sys
P = sys.argv[1] + '/'
TWO = [dict(n=5), dict(n=20, o=1)]
SRC = 'Class %s::s::N { n: Integer[1]; o: Integer[0..1]; }\n'
E = 'Class %s::t::E [ %s ] { i: Integer[1]; j: Integer[1]; k: Integer[1]; o: Integer[0..1];%s }\n'
# name: (rule, tree, data, extra members, functions)
Q = {
 'or':      ("($this.i < 10) || ($this.j == 1)", 'i', TWO, '', ''),
 'notree':  ("($this.i < 10) || ($this.j == 1)", 'o', TWO, '', ''),
 'and':     ("($this.i < 10) && ($this.j == 1)", 'i', TWO, '', ''),
 'iff':     ("if($this.i < 10, |true, |$this.j == 1)", 'i', TWO, '', ''),
 'always':  ("$this.j > 1", 'i', TWO, '', ''),
 'first':   ("($this.j == 1) || ($this.i < 10)", 'i', TWO, '', ''),
 'nott':    ("!($this.j == 1)", 'i', TWO, '', ''),
 'nested':  ("($this.i > 100) || (($this.i < 10) && ($this.j == 1))", 'i', TWO, '', ''),
 'optnull': ("($this.o == 1) || ($this.j == 1)", 'i', TWO, '', ''),
 'twosides':("if($this.i < 10, |$this.j == 1, |$this.k == 1)", 'i', TWO, '', ''),
 'eagerarg':("PK::t::f($this.i < 10, $this.j)", 'i', TWO, '', 'function PK::t::f(a: Boolean[1], b: Integer[1]): Boolean[1] { $a || ($b > 1) }\n'),
 'unusedarg':("PK::t::g($this.i, $this.j)", 'i', TWO, '', 'function PK::t::g(a: Integer[1], b: Integer[1]): Boolean[1] { $a < 10 }\n'),
 'letunused':("$this.d()", 'i', TWO, ' d() { let x = $this.j; ($this.i < 10); }: Boolean[1];', ''),
 'qual':    ("$this.number > 1", 'i', TWO, ' number() { $this.j }: Integer[1];', ''),
 'nulland': ("($this.i < 10) && ($this.j == 1)", 'i', [dict(o=1)], '', ''),
 'nullplain':("($this.i < 10) && ($this.o == 1)", 'i', [dict(o=1)], '', ''),
}
pure = []; mp = []; rt = []; svc = []; args = []
for n, (rule, tree, data, extra, fns) in Q.items():
    pk = 'q' + n
    pure.append(fns.replace('PK', pk) + SRC % pk + E % (pk, rule.replace('PK', pk), extra))
    mp.append('Mapping %s::t::M ( *%s::t::E: Pure { ~src %s::s::N i: $src.n, o: $src.o } )\n' % (pk, pk, pk))
    rt.append("Runtime %s::t::R { mappings: [ %s::t::M ]; connections: [ ModelStore: [ j: #{ JsonModelConnection { class: %s::s::N; url: 'data:application/json,%s'; } }# ] ]; }\n"
              % (pk, pk, pk, json.dumps(data, separators=(',', ':'))))
    q = '%s::t::E.all()->graphFetchChecked(#{%s::t::E{%s}}#)->serialize(#{%s::t::E{%s}}#)' % (pk, pk, tree, pk, tree)
    svc.append('''Service demo::S_%s
{
  pattern: '/demo/%s';
  documentation: 'x';
  execution: Single { query: |%s; mapping: %s::t::M; runtime: %s::t::R; }
  testSuites: [ s_%s: { tests: [ t: { serializationFormat: PURE; asserts: [ a: EqualToJson #{ expected: ExternalFormat #{ contentType: 'application/json'; data: '[]'; }#; }# ] } ] } ]
}
''' % (pk, pk, q, pk, pk, pk))
    args.append('--testable=demo::S_' + pk)
open(P + 'j.pure', 'w').write('###Pure\n' + ''.join(pure) + '###Mapping\n' + ''.join(mp) + '###Runtime\n' + ''.join(rt) + '###Service\n' + ''.join(svc))
open(P + 'args', 'w').write(' '.join(args)); print(len(args), 'questions')
