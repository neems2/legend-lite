import difflib
for l in open('bad.tsv'):
    p=l.rstrip('\n').split('\t')
    print('==',p[1],p[3],'->',p[4],'|',p[2])
    print('   A',p[5][:60],'\n   B',p[6][:90] if p[6].startswith('SQL') else p[6][:60]+' '+str(len(p[6])))
