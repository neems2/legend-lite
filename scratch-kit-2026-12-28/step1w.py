def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('core/src/main/java/com/legend/resolver/AssociationJoins.java',[
('''            associationBindingInClosure(String mappingFqn, String assocFqn) {
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
''','''            associationBindingInClosure(String mappingFqn, String assocFqn) {
        return inClosure(mappingFqn, m -> m.associationBinding(assocFqn));
    }

    /** What {@code of} finds in {@code mappingFqn}, else in a mapping it includes, nearest first. */
    private <T> java.util.Optional<T> inClosure(String mappingFqn,
            java.util.function.Function<com.legend.model.MappingDefinition, @com.legend.base.Nullable T> of) {
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
'''),
('''            var hit = m.get().associationBinding(assocFqn);
''','''            T hit = of.apply(m.get());
'''),
('''        var withheld = ctx.mappingAssociationPoison(mappingFqn, assoc.qualifiedName())
''','''        var withheld = inClosure(mappingFqn, m -> ctx.mappingAssociationPoison(m.qualifiedName(),
                assoc.qualifiedName()).orElse(null))
'''),
])
