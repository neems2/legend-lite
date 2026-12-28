import subprocess
T='core/src/test/java/com/legend/'
def edit(path, pairs):
    s=open(path,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(path,s.count(a),a[:80])
        s=s.replace(a,b)
    open(path,'w',encoding='utf-8').write(s)
main=subprocess.run(['git','show','origin/main:'+T+'integration/LegendLiteGapTest.java'],capture_output=True,text=True).stdout
i=main.index('    /** A gap of lite\'s in a mapping is no model error'); j=main.index('    private void rejectsWith(')
helper=main[i:j]
i=main.index('    @DisplayName("an M2M explosion (prop*:)'); j=main.index('    }\n',i)
test=main[i:j]
p=T+'integration/LegendLiteGapTest.java'
s=open(p,encoding='utf-8').read()
k=s.index('    /** A gap of lite\'s in a line of {@code demo::Tgt}')
s=s[:k]+helper+s[k:]
i=s.index('    @DisplayName("an M2M explosion (prop*:)'); j=s.index('    }\n',i)
s=s[:i]+test+s[j:]
open(p,'w',encoding='utf-8').write(s)
p=T+'normalizer/MappingNormalizerTest.java'
s=open(p,encoding='utf-8').read()
i=s.index('void m2mExplosion_poisonsAccurately'); a='String reason = unsupported(parsed);'
k=s.index(a,i); assert k-i<1200
s=s[:k]+'String reason = poisonReasons(parsed);'+s[k+len(a):]
open(p,'w',encoding='utf-8').write(s)
