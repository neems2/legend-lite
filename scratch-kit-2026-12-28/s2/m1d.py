import re
R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/'
p=R+'test/resources/worked-answers/mapped-unsupported.txt'; s=open(p,encoding='utf-8').read()
w=open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/w1.txt',encoding='utf-8').read()
for k in ("GroupedJoined","GroupedJoinedOdd","GroupedOddJoined","GroupedJoinedBlock"):
    m=re.search(r"kinds/%s_total: .*?but was: <(.*)>$"%k,w,re.M); assert m,k
    t=m.group(1).replace("<NL>","\n"); i=s.index("@@q kinds %s_total "%k); j=s.index("[?]",i); s=s[:j]+t+s[j+3:]
open(p,'w',encoding='utf-8').write(s)
