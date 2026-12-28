def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/'
sub(R+'compiler/spec/typed/TypedRefusal.java',[
('''    /** Whether the refusal is lite's, not the model's: a call to a function nothing defines, or a construct lite
     *  cannot type yet -- refused as not supported. */
    public boolean unsupported() {
        return com.legend.error.UnknownFunctionException.in(error)
                || error instanceof com.legend.error.NotImplementedException;
    }
''','''    /** Whether the refusal is a gap of lite's: a line lite does not support yet, and no mistake of the model's. */
    public boolean gap() {
        return error instanceof com.legend.error.NotImplementedException;
    }

    /** Whether the refusal is worded as not supported: a {@link #gap}, or a call to a function nothing defines, which
     *  may be one lite lacks. */
    public boolean unsupported() {
        return gap() || com.legend.error.UnknownFunctionException.in(error);
    }
'''),
])
sub(R+'resolver/StackBuilder.java',[
('value instanceof TypedRefusal refusal && refusal.unsupported()','value instanceof TypedRefusal refusal && refusal.gap()'),
('v instanceof TypedRefusal refusal && refusal.unsupported()','v instanceof TypedRefusal refusal && refusal.gap()'),
('a.over() == null && !in.get(0).unsupported()','a.over() == null && !in.get(0).gap()'),
])
sub(R+'normalizer/ImplicitInheritance.java',[
('''        /** The class each property is one of: a set's routes are keyed by the property's name. */
        private final Map<String, String> owners = new HashMap<>();
''',''),
('''            owners.clear();
''',''),
('''        /** Line {@code at}, of {@code property} of {@code owner}, to the set {@code setId}. A property routed under
         *  two owners has no place in a set's routes, which are keyed by its name: a gap of lite's, refused when a
         *  query needs it. */
        private void line(String property, @Nullable String setId, String owner, @Nullable Declared declared, int at) {
            String prior = owners.putIfAbsent(property, owner);
            if (prior != null && !prior.equals(owner)) {
                throw new NotImplementedException(
                        UnionSynthesis.routedUnderTwoOwners(property, prior, owner, md.qualifiedName()));
            }
''','''        /** Line {@code at}, of {@code property}, to the set {@code setId}. */
        private void line(String property, @Nullable String setId, @Nullable Declared declared, int at) {
'''),
])
s=open(R+'normalizer/ImplicitInheritance.java',encoding='utf-8').read()
for a,b in [('line(join.propertyName(), join.targetSetId(), owner, declared, i);','line(join.propertyName(), join.targetSetId(), declared, i);'),
            (''': otherwise.fallbackSetId(), owner, declared, i);''',''': otherwise.fallbackSetId(), declared, i);''')]:
    assert s.count(a)==1,a
    s=s.replace(a,b)
open(R+'normalizer/ImplicitInheritance.java','w',encoding='utf-8').write(s)
