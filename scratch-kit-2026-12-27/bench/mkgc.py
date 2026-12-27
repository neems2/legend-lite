B='/tmp/claude-0/s/042001204567/scratchpad/s6/bench/'
s=open(B+'chrome-one.mjs').read()
# the page warms up with `warm` compiles, then waits: the timed compiles run under a trace of the collector
i=s.index('  for (let r = 0;'); 
s=s[:i]+"  let answer = ''; window.compiles = (from, n) => { const times = [];\n"+s[i:]
s=s.replace("for (let r = 0; r < ${Number(warm) + Number(runs)}; r++) {","for (let r = from; r < from + n; r++) {")
open(B+'gc-trace.mjs','w').write(s)
