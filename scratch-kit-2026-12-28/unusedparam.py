# Methods of a folder of Java files with a ModelBuilder parameter their body never names.
import re,sys,os
d=sys.argv[1]
for f in sorted(os.listdir(d)):
    if not f.endswith('.java'): continue
    s=open(os.path.join(d,f)).read()
    for m in re.finditer(r'\n    (?:    )?(?:(?:private|static|public|protected|final) )*[\w<>\[\]\.@, ?]+? (\w+)\(([^;{}]*?)\)\s*(?:throws [\w, .]+)?\{', s):
        params=m.group(2)
        mm=re.search(r'\bModelBuilder (\w+)\b', params)
        if not mm: continue
        i=m.end(); depth=1
        while depth and i<len(s):
            c=s[i]
            if c=='{': depth+=1
            elif c=='}': depth-=1
            i+=1
        body=s[m.end():i]
        n=len(re.findall(r'\b%s\b'%mm.group(1), body))
        if n==0: print(f, m.group(1), 'line', s[:m.start()].count('\n')+2)
