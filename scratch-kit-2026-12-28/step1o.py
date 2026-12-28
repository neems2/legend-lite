def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/'
sub(R+'resolver/Substitution.java',[
('''            TypedSpec cur = target.bindings().get(path.get(0));
            int hop = 1;
            while (cur != null && hop < path.size()) {
                TypedSpec inner = cur;
                if (inner instanceof TypedNativeCall c1 && c1.args().size() == 1
                        && com.legend.builtin.Pure.isToOneCall(c1.callee().qualifiedName())) {
                    inner = c1.args().get(0);
                }
                var ow = otherwiseOf(inner);
                if (ow != null) {
                    inner = ow.args().get(0);
                }
                if (inner instanceof TypedNewInstance ni
                        && ni.properties().containsKey(path.get(hop))) {
                    cur = ni.properties().get(path.get(hop));
                    hop++;
                } else {
                    cur = null;
                }
            }
''','''            TypedSpec cur = embeddedAt(target.bindings().get(path.get(0)), path, 1);
'''),
('''                TypedSpec curT = ha.targetBindings().get(path.get(1));
                int h = 2;
                while (curT != null && h < path.size()) {
                    TypedSpec inner4 = curT;
                    if (inner4 instanceof TypedNativeCall c4
                            && c4.args().size() == 1
                            && com.legend.builtin.Pure.isToOneCall(c4.callee().qualifiedName())) {
                        inner4 = c4.args().get(0);
                    }
                    var ow4 = otherwiseOf(inner4);
                    if (ow4 != null) {
                        inner4 = ow4.args().get(0);
                    }
                    if (inner4 instanceof TypedNewInstance ni4
                            && ni4.properties().containsKey(path.get(h))) {
                        curT = ni4.properties().get(path.get(h));
                        h++;
                    } else {
                        curT = null;
                    }
                }
''','''                TypedSpec curT = embeddedAt(ha.targetBindings().get(path.get(1)), path, 2);
'''),
])
