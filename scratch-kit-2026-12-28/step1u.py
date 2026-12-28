def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('core/src/main/java/com/legend/normalizer/MappingNormalizer.java',[
('''        SetNode.Bound key = new SetNode.Bound(cf.name(), cf.value(), cf.isLocal());
        if (fields.put(cf.name(), key) == null
                || !MappingReferences.dataTypeMappedAgain(lines, pm, declared, at)) {
            return again;
        }
''','''        SetNode.Bound key = new SetNode.Bound(cf.name(), cf.value(), cf.isLocal());
        SetNode.Bound before = fields.put(cf.name(), key);
        if (before == null) {
            return again;
        }
        if (before.value() instanceof SetNode.Unsupported) {
            fields.put(cf.name(), before);      // its other lines alone are not the property's rows
        }
        if (!MappingReferences.dataTypeMappedAgain(lines, pm, declared, at)) {
            return again;
        }
'''),
('''    /**
     * One line's field into a set's or an embedded mapping's constructor: a later line of a property replaces the
     * field, as before (a property routed to two sets, or embedded and joined, is one field).
''','''    /**
     * One line's field into a set's or an embedded mapping's constructor: a later line of a property replaces the
     * field, as before (a property routed to two sets, or embedded and joined, is one field), but one that lite
     * cannot write.
'''),
])
