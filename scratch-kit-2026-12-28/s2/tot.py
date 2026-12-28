import sys
a,b=sys.argv[1:3]; d='/tmp/claude-0/s/042001204567/scratchpad/s6/plancount/cells/'
def tot(x,c):
    n=by=0
    for l in open(f'{d}{x}-{c}.txt'):
        k,v=l.rstrip('\n').split('\t'); v=int(v)
        if k=='bytes allocated': by=v
        else: n+=v
    return n,by
for c in ('json-projects','json-trading','lite-projects','lite-trading'):
    m,f=tot(a,c),tot(b,c); print(f'{c}: calls {m[0]:,} to {f[0]:,} ({100*(f[0]/m[0]-1):+.2f}%), bytes {m[1]:,} to {f[1]:,} ({100*(f[1]/m[1]-1):+.2f}%)')
