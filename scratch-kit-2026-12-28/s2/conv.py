# conv.py <file> <the builder's name there>: the plain building calls as the builder's operations
import re, sys
p, b = sys.argv[1], sys.argv[2]
s = open(p).read()

def close(s, i):
    """the index after the bracket matching the one at i"""
    d = 0; q = None; j = i
    while j < len(s):
        c = s[j]
        if q:
            if c == '\\': j += 1
            elif c == q: q = None
        elif c in '"\'': q = c
        elif s.startswith('//', j): j = s.index('\n', j)
        elif c in '([{': d += 1
        elif c in ')]}':
            d -= 1
            if d == 0: return j + 1
        j += 1
    raise ValueError(s[i:i + 60])

def parts(t):
    """the comma-separated arguments of the text of an argument list"""
    out = []; d = 0; q = None; at = 0; j = 0
    while j < len(t):
        c = t[j]
        if q:
            if c == '\\': j += 1
            elif c == q: q = None
        elif c in '"\'': q = c
        elif c in '([{': d += 1
        elif c in ')]}': d -= 1
        elif c == ',' and d == 0: out.append(t[at:j]); at = j + 1
        j += 1
    if t[at:].strip(): out.append(t[at:])
    return [x.strip() for x in out]

def each(name, f):
    """every call `name(...)`, innermost last, replaced by f(its arguments)"""
    global s
    i = len(s)
    while True:
        i = s.rfind(name + '(', 0, i)
        if i < 0: return
        if i and (s[i-1].isalnum() or s[i-1] in '_.'):
            continue
        k = i + len(name); e = close(s, k)
        r = f(parts(s[k+1:e-1]))
        if r is not None: s = s[:i] + r + s[e:]

def listed(a):
    """the elements where a is List.of(...), else None"""
    m = re.match(r'List\s*\.of\(', a)
    return parts(a[m.end():-1]) if m and close(a, m.end()-1) == len(a) else None

def varargs(op):
    def f(a):
        if len(a) < 2: return f'{b}.{op}({", ".join(a)})'
        l = listed(a[-1])
        return f'{b}.{op}({", ".join(a[:-1] + (l if l is not None else [a[-1]]))})'
    return f
one = lambda op: (lambda a: f'{b}.{op}({", ".join(a)})')
each('SetNodes.type', lambda a: f'@@TYPE({", ".join(a)})')
each('SetNodes.platform', varargs('call'))
each('SetNodes.exact', varargs('exact'))
each('SetNodes.infixRun', varargs('run'))
each('SetNodes.among', one('among'))
each('SetNodes.infixRunAmong', one('runAmong'))
each('SetNodes.tableRead', one('table'))
for k, op in {'Trusted': 'one', 'Whole': 'whole', 'Text': 'text', 'Real': 'real', 'Truth': 'truth', 'EnumOf': 'enumValue',
              'Read': 'read', 'Pure': 'written', 'Many': 'many'}.items():
    each('new SetNode.' + k, one(op))
    each('new com.legend.model.SetNode.' + k, one(op))
each(b + '.many', lambda a: f'{b}.none()' if a == ['List.of()'] else None)
def typed(op):
    def f(a):
        t = re.match(r'@@TYPE\((.*)\)$', a[-1], re.S)
        return f'{b}.{op}({", ".join(a[:-1])}, {t.group(1)})' if t else None
    return f
def call(a):
    t = re.match(r'@@TYPE\((.*)\)$', a[-1], re.S)
    if t and a[0] in ('"cast"', '"to"') and len(a) == 3: return f'{b}.{a[0][1:-1]}({a[1]}, {t.group(1)})'
    if a[0] == '"if"' and len(a) == 4:
        arms = [re.match(r'new SetNode\.Lambda\(List\.of\(\), List\.of\((.*)\)\)$', x, re.S) for x in a[2:]]
        if all(arms): return f'{b}.choice({a[1]}, {arms[0].group(1)}, {arms[1].group(1)})'
    return None
each(b + '.call', call)
def exact(a):
    t = re.match(r'@@TYPE\((.*)\)$', a[-1], re.S)
    if a[0] == 'Pure.Lite.CAST_AS_DECLARED': return f'{b}.convertedAsDeclared({a[1]}, {t.group(1)})' if t else f'{b}.textAsDeclared({a[1]})' if len(a) == 2 else None
    if a[0] == 'Pure.Lite.TYPE_AS_DECLARED': return f'{b}.takenAsDeclared({a[1]}, {t.group(1)})' if t else f'{b}.takenAsText({a[1]})' if len(a) == 2 else None
    return None
each(b + '.exact', exact)
s = s.replace('@@TYPE(', 'SetNodes.type(')
open(p, 'w').write(s)
print(p.split('/')[-1], 'left:', len(re.findall(r'SetNodes?\.\w', s)))
