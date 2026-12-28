import re,sys,glob
root=sys.argv[1]; fix=len(sys.argv)>2
for f in sorted(glob.glob(root+'/*.java')):
    s=open(f).read()
    body=re.sub(r'^import .*$','',s,flags=re.M)
    out=s
    for m in re.finditer(r'^import (static )?([\w.]+)\.(\w+);\n',s,flags=re.M):
        n=m.group(3)
        if not re.search(r'(?<![\w.])'+n+r'\b',body):
            print(f.split('/')[-1],'unused',m.group(2)+'.'+n)
            if fix: out=out.replace(m.group(0),'')
    if out!=s: open(f,'w').write(out)
