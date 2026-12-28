def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/'
sub(R+'resolver/Substitution.java',[
('''    private static @com.legend.base.Nullable TypedSpec descendLeaf(
            @com.legend.base.Nullable TypedSpec cur, List<String> path, int hop) {
        int h = hop;
        while (cur != null && h < path.size()) {
            TypedSpec inner = cur;
            if (inner instanceof TypedNativeCall c && c.args().size() == 1
                    && com.legend.builtin.Pure.isToOneCall(c.callee().qualifiedName())) {
                inner = c.args().get(0);
            }
            var ow = otherwiseOf(inner);
            if (ow != null) {
                inner = ow.args().get(0);
            }
            if (inner instanceof TypedNewInstance ni
                    && ni.properties().containsKey(path.get(h))) {
                cur = ni.properties().get(path.get(h));
                h++;
            } else {
                cur = null;
            }
        }
        if (cur instanceof TypedNativeCall c && c.args().size() == 1
''','''    /** What the embedded objects {@code value} builds bind from hop {@code at} of {@code path} on; null where one binds
     *  none. A path through a property its mapping's typing refused is refused, in its own words. */
    private static @com.legend.base.Nullable TypedSpec embeddedAt(
            @com.legend.base.Nullable TypedSpec value, List<String> path, int at) {
        TypedSpec cur = value;
        for (int hop = at; cur != null && hop < path.size(); hop++) {
            if (Pipelines.unwrapToOne(cur) instanceof com.legend.compiler.spec.typed.TypedRefusal refused) {
                throw refused.atUse();
            }
            TypedNewInstance built = embeddedPartialOf(cur);
            cur = built == null ? null : built.properties().get(path.get(hop));
        }
        return cur;
    }

    private static @com.legend.base.Nullable TypedSpec descendLeaf(
            @com.legend.base.Nullable TypedSpec value, List<String> path, int hop) {
        TypedSpec cur = embeddedAt(value, path, hop);
        if (cur instanceof TypedNativeCall c && c.args().size() == 1
'''),
])
sub(R+'normalizer/UnionSynthesis.java',[
('''                + "' and '" + ownerCls + "', in one class mapping; routes are keyed"
                + " by property name, so the mapping cannot be normalized; mapping=" + mapping;
''','''                + "' and '" + ownerCls + "', in one class mapping; routes are keyed"
                + " by property name; mapping=" + mapping;
'''),
])
