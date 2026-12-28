N='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/normalizer/'
class F:
    def __init__(f,name,base=N): f.p=base+name+'.java'; f.s=open(f.p,encoding='utf-8').read(); f.n=name
    def r(f,a,b,n=1):
        assert f.s.count(a)==n,(f.n,f.s.count(a),a[:140]); f.s=f.s.replace(a,b)
    def cut(f,a,b,new,doc=False):
        """from the start of a (or of the javadoc before it) to the start of b"""
        assert f.s.count(a)==1,(f.n,f.s.count(a),a[:140]); i=f.s.index(a)
        if doc:
            k=f.s.rfind('    /**',0,i); assert f.s[k:i].count('*/')==1,(f.n,'no javadoc',a[:80]); i=k
        j=f.s.index(b,i+1); f.s=f.s[:i]+new+f.s[j:]
    def method(f,a,new,doc=True):
        """the whole method that starts with a, its javadoc with it"""
        assert f.s.count(a)==1,(f.n,f.s.count(a),a[:140]); i=f.s.index(a)
        j=f.s.index("\n    }\n",i)+7
        if doc:
            k=f.s.rfind('    /**',0,i)
            if k>=0 and f.s[k:i].count('*/')==1 and '\n    }\n' not in f.s[k:i]: i=k
        f.s=f.s[:i]+new+f.s[j:]
    def save(f): open(f.p,'w',encoding='utf-8').write(f.s)
