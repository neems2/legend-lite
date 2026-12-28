S='/tmp/claude-0/s/042001204567/scratchpad/'
L=open(S+'s6/s2/summary.txt',encoding='utf-8').read().split('\n')
def cut(a,b): return '\n'.join(L[a-1:b]).strip()+'\n\n'
def line(prefix): 
    m=[i+1 for i,l in enumerate(L) if l.startswith(prefix)]; assert len(m)==1,(prefix,m); return m[0]
head=open(S+'s6/s2/notes-head.md',encoding='utf-8').read()
out=head+'\n---\n\n# From the earlier session\'s own notes\n\nWritten on 2026-12-27 at about 16:50 UTC, before the review of step 1 came in: where they and the top of this file differ, the top is newer. '
out+='Paths under `/tmp` and names such as `$S`, `$W`, `$O`, `s1`, `p1` are of the old session\'s disk; its scripts are saved on branch `claude/compile-bench-kit-179807194316838`, folder `scratch-kit-2026-12-27` (`$S` there), the rest is gone.\n\n'
out+=cut(line('## 1. '),line('**Status lines the user has had')-1)
out+=cut(line('**What else I have told the user'),line('**SECURITY/SAFETY')-1)
out+=cut(line('## 2. '),line('## 3. ')-1)
out+='## 3. The code\n\n'+cut(line("**STEP 1's product code"),line('**The benchmark kit')-1)
out+=cut(line('**The benchmark kit'),line('## 4. ')-1)
out+=cut(line('## 4. '),line('## 5. ')-1)
out+='## 5. Results\n\n'+cut(line('**Checks of step 1 from before'),line('**Still open for step 1')-1)
out+=cut(line('## 6. '),line('## 7. ')-1)
p=S+'mapping-compile-private-notes.md'
open(p,'w',encoding='utf-8').write(out); print(p,len(out))
