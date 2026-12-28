import re,sys
src,out=sys.argv[1:3]; s=open(src).read()
def sub(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:100]); s=s.replace(a,b)
# the model a sole function is of, named
pat=re.compile(r'        FunctionDefinition fn = soleSynth\(normalizeViaPipeline\(parsed\)\);\n((?:(?!\n    \}).)*?)        assertWritten\(\?, fn,',re.S)
while True:
    s,n=pat.subn(lambda m:'        NormalizedModel normalized = normalizeViaPipeline(parsed);\n        FunctionDefinition fn = soleSynth(normalized);\n'+m.group(1)+'        assertWritten(normalized, fn,',s)
    if not n: break
# the sets that extend another
for c in ('Employee','Employee','C'): 
    m=re.search(r'        assertWritten\(\?, \?, "(@extends_\w+@)"\);',s)
    if m:
        s=s[:m.start()]+f'        assertWritten(normalizeViaPipeline(parsed), "::{c}", "{m.group(1)}");'+s[m.end():]
m=re.findall(r'assertWritten\([^;]*;',s)
open(out,'w').write(s)
for x in m:
    if '?' in x: print(x)
# what else is left alone
for w in ('PureWriter',): print(w,[s[:k.start()].count('\n')+1 for k in re.finditer(w,s)])
