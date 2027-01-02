import collections,sys
S='/tmp/claude-0/s/729287805208/scratchpad/'
rows=[]
alike=0
for t in ['core_tests_integration','core_tests_normalizer','core_tests_planner']:
    for l in open(S+'wt/bazel-testlogs/core/'+t+'/test.log',encoding='utf-8',errors='replace'):
        if l.startswith('ROAD\t'):
            p=l.rstrip('\n').split('\t')
            if len(p)>=5: rows.append(p+['']*(6-len(p)))
        if 'do not write it alike' in l: alike+=1
open(S+sys.argv[1],'w').write('\n'.join('\t'.join(r) for r in rows)+'\n')
c=collections.Counter(r[1] for r in rows); print(len(rows), dict(c), 'new code %.2f%%'%(100-100*c['FOLD']/len(rows)))
print('lines with "do not write it alike":', alike)
f=[r for r in rows if r[1]=='FOLD']
why=collections.Counter(r[3].replace('shared: ','') for r in f)
for w,n in why.most_common(int(sys.argv[2]) if len(sys.argv)>2 else 30): print(n,w)
