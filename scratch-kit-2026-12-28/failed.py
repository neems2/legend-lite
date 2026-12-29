# failed.py <ci dir>: the tests that failed in the downloaded shards, each with its first words
import sys,re,glob,os
import xml.etree.ElementTree as E
d=sys.argv[1]; w=int(sys.argv[2]) if len(sys.argv)>2 else 300; seen=set()
for x in sorted(glob.glob(d+'/*/bazel-testlogs/**/test.xml',recursive=True)):
    t=x.split('bazel-testlogs/')[1][:-9]
    try: r=E.parse(x).getroot()
    except Exception as e: print('?',t,e); continue
    for c in r.iter('testcase'):
        for f in list(c.findall('failure'))+list(c.findall('error')):
            k=(t,c.get('classname'),c.get('name'))
            if k in seen: continue
            seen.add(k); print(t,'|',c.get('classname'),c.get('name'),'|',re.sub(r'\s+',' ',(f.get('message') or f.text or ''))[:w])
for l in sorted(glob.glob(d+'/*/bazel-testlogs/**/test.log',recursive=True)):
    if not os.path.exists(l[:-3]+'xml'):
        t=l.split('bazel-testlogs/')[1][:-9]; s=re.split(r'-{70,}\n',open(l,errors='replace').read(),maxsplit=1)[-1].strip()
        if re.search(r'^(FAIL|\+\+\+ |ERROR|FAILED)|differ|out of date',s,re.M): print(t,'| no xml |',re.sub(r'\s+',' ',s)[:w])
