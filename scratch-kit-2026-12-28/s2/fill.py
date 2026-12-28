# puts each converted test's text in its place, from the failures of a run
import re,glob
S='/tmp/claude-0/s/042001204567/scratchpad/s6/'; T=S+'../wt/ops/core/src/test/java/com/legend/normalizer/MappingNormalizerTest.java'
s=open(T).read(); got={}
for f in glob.glob(S+'unit/tests.run.*'):
    for l in open(f):
        m=re.search(r'expected: <@(\w+)@> but was: <(.*)>$',l.rstrip('\n'))
        if m: got[m.group(1)]=m.group(2).replace('<NL>','\n')
        m=re.search(r'expected: <\[@(\w+?)1@, @\w+@\]> but was: <\[(.*)\]>$',l.rstrip('\n'))
        if m:
            a,b=re.split(r', (?=#>\{|model::\w+\.all)',m.group(2).replace('<NL>','\n'),1); got[m.group(1)+'1']=a; got[m.group(1)+'2']=b
def lit(text,ind):
    p=' '*ind; out=['"""']
    for line in text.replace('\\','\\\\').split('\n'):
        while len(p)+len(line)>118:
            k=line.rfind(', ',40,118-len(p)-3)
            if k<0: break
            out.append(p+line[:k+1]+'\\'); line=line[k+1:]
            # a leading space would be stripped as indentation: keep it on the line before
            if line.startswith(' '): out[-1]=out[-1][:-1]+' \\'; line=line[1:]
        out.append(p+line)
    return '\n'.join(out)+'"""'
n=0
for name,text in got.items():
    a=f'"@{name}@"'
    if a not in s: print('not there',name); continue
    if '\n' not in text and len(text)<70: s=s.replace(a,'"'+text.replace('"','\\"')+'"')
    else: s=s.replace(a,lit(text,16))
    n+=1
open(T,'w').write(s); print(n,'filled; left',re.findall(r'"@(\w+)@"',s), max(len(l) for l in s.split('\n')))
