def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('StackBuilder.java',[
('''    /** What the stack refuses because a model-to-model arm does, by the stack's own name for it (a property, or a
     *  subtype's): a read of it would answer for the other arms alone. Projected by no arm, it leaves a query that does
     *  not read it be. What an arm that reads its own rows refuses stays in its projection, and refuses every query. */
    private Map<String, TypedRefusal> refused(String classFqn, List<ClassSource> arms) {
        Map<String, TypedRefusal> out = new LinkedHashMap<>();
        for (ClassSource a : arms) {
            if (a.over() == null) {
                continue;
            }
            for (var e : a.bindings().entrySet()) {
                if (Pipelines.unwrapToOne(e.getValue()) instanceof TypedNewInstance) {
                    continue;   // an embedded constructor's refusals are its own properties'
                }
                List<TypedRefusal> in = TypedRefusal.in(List.of(e.getValue()));
                if (in.isEmpty()) {
                    continue;
                }
                if (ctx.findProperty(classFqn, e.getKey()).isPresent()) {
                    out.putIfAbsent(e.getKey(), in.get(0));
                }
                for (String target : ancestorsBelow(a.classFqn(), classFqn)) {
                    if (ctx.findProperty(target, e.getKey()).isPresent()) {
                        out.putIfAbsent(ClassMapping.subTypeColumn(target, e.getKey()), in.get(0));
                    }
                }
            }
        }
        return out;
    }
''','''    /** What the stack refuses because an arm does, by the stack's own name for it (a property, a subtype's, a local of
     *  the mapping's): a read of it would answer for the other arms alone. Projected by no arm, it leaves a query that
     *  does not read it be. A mistake in the mapping of an arm that reads its own rows is no gap of lite's: it stays in
     *  the arm's projection, and refuses every query. */
    private Map<String, TypedRefusal> refused(String classFqn, List<ClassSource> arms) {
        Map<String, TypedRefusal> out = new LinkedHashMap<>();
        for (ClassSource a : arms) {
            for (var e : a.bindings().entrySet()) {
                if (Pipelines.unwrapToOne(e.getValue()) instanceof TypedNewInstance ctor) {
                    // an embedded constructor's refusals are its own properties' (collectEmbedded); a subtype's is
                    // read by its leaves' columns
                    ctor.properties().forEach((leaf, value) -> {
                        if (value instanceof TypedRefusal refusal && refusal.unsupported()) {
                            subtypeColumns(a, classFqn, e.getKey()).forEach(
                                    c -> out.putIfAbsent(c + "__" + leaf, refusal));
                        }
                    });
                    continue;
                }
                List<TypedRefusal> in = TypedRefusal.in(List.of(e.getValue()));
                if (in.isEmpty() || a.over() == null && !in.get(0).unsupported()
                        && isValue(e.getValue().info().type())) {
                    continue;
                }
                if (ctx.findProperty(classFqn, e.getKey()).isPresent()
                        || ctx.findProperty(a.classFqn(), e.getKey()).isEmpty()) {
                    out.putIfAbsent(e.getKey(), in.get(0));
                }
                subtypeColumns(a, classFqn, e.getKey()).forEach(c -> out.putIfAbsent(c, in.get(0)));
            }
        }
        return out;
    }

    /** The columns the stack of {@code root} dispatches {@code property} of the arm {@code a} by, one for each class
     *  between the two that has it. */
    private List<String> subtypeColumns(ClassSource a, String root, String property) {
        return ancestorsBelow(a.classFqn(), root).stream()
                .filter(target -> ctx.findProperty(target, property).isPresent())
                .map(target -> ClassMapping.subTypeColumn(target, property)).toList();
    }
'''),
('''    /** The embedded distribution: dotted ctor path -> projectable leaves,
     * path -> the ctor class the stack rebuilds, the top properties, and
     * path -> class-typed same-name reads (navigations the lifts serve), and
     * the paths an arm reads out of a document ({@link DocumentInstance}). */
    record Embedded(Map<String, LinkedHashSet<String>> subs, Map<String, String> inner,
            LinkedHashSet<String> tops, Map<String, LinkedHashSet<String>> navSubs, Set<String> documents) {
    }
''','''    /** The embedded distribution: dotted ctor path -> projectable leaves,
     * path -> the ctor class the stack rebuilds, the top properties, and
     * path -> class-typed same-name reads (navigations the lifts serve), and
     * the paths an arm reads out of a document ({@link DocumentInstance}), and
     * path -> the leaves an arm refuses, which the stack does ({@link #refused}). */
    record Embedded(Map<String, LinkedHashSet<String>> subs, Map<String, String> inner,
            LinkedHashSet<String> tops, Map<String, LinkedHashSet<String>> navSubs, Set<String> documents,
            Map<String, Map<String, TypedRefusal>> refused) {
    }
'''),
('''        Set<String> poisoned = new LinkedHashSet<>();
        Set<String> documents = new LinkedHashSet<>();
        for (ClassSource a : arms) {
''','''        Set<String> poisoned = new LinkedHashSet<>();
        Set<String> documents = new LinkedHashSet<>();
        Map<String, Map<String, TypedRefusal>> refused = new LinkedHashMap<>();
        for (ClassSource a : arms) {
'''),
('''                    collectLeaves(e.getKey(), e.getKey(), ni, a.rowVar(), subs, inner, poisoned,
                            pathClasses, navSubs, documents);
''','''                    collectLeaves(e.getKey(), e.getKey(), ni, a.rowVar(), subs, inner, poisoned,
                            pathClasses, navSubs, documents, refused);
'''),
('''            inner.keySet().removeIf(off);
            subs.keySet().removeIf(off);
            navSubs.keySet().removeIf(off);
        }
        for (String bad : poisoned) {
            subs.keySet().removeIf(k -> k.equals(bad) || k.startsWith(bad + "."));
            inner.keySet().removeIf(k -> k.equals(bad) || k.startsWith(bad + "."));
            navSubs.keySet().removeIf(k -> k.equals(bad) || k.startsWith(bad + "."));
        }
''','''            inner.keySet().removeIf(off);
            subs.keySet().removeIf(off);
            navSubs.keySet().removeIf(off);
            refused.keySet().removeIf(off);
            refused.getOrDefault(path, new LinkedHashMap<>()).keySet()
                    .removeIf(leaf -> ctx.findProperty(decl0, leaf).isEmpty());
        }
        // a leaf an arm refuses is no arm's
        refused.forEach((path, leaves) -> leaves.keySet().forEach(leaf -> {
            subs.getOrDefault(path, new LinkedHashSet<>()).remove(leaf);
            navSubs.getOrDefault(path, new LinkedHashSet<>()).remove(leaf);
            poisoned.add(path + "." + leaf);
        }));
        for (String bad : poisoned) {
            java.util.function.Predicate<String> at = k -> k.equals(bad) || k.startsWith(bad + ".");
            subs.keySet().removeIf(at);
            inner.keySet().removeIf(at);
            navSubs.keySet().removeIf(at);
            refused.keySet().removeIf(at);
        }
'''),
('''        for (String k : navSubs.keySet()) {
            tops.add(k.contains(".") ? k.substring(0, k.indexOf('.')) : k);
        }
        return new Embedded(subs, inner, tops, navSubs, documents);
''','''        for (String k : navSubs.keySet()) {
            tops.add(k.contains(".") ? k.substring(0, k.indexOf('.')) : k);
        }
        for (String k : refused.keySet()) {
            tops.add(k.contains(".") ? k.substring(0, k.indexOf('.')) : k);
        }
        return new Embedded(subs, inner, tops, navSubs, documents, refused);
'''),
('''            Map<String, LinkedHashSet<String>> pathClasses,
            Map<String, LinkedHashSet<String>> navSubs, Set<String> documents) {
        inner.putIfAbsent(path, ni.classFqn());
''','''            Map<String, LinkedHashSet<String>> pathClasses,
            Map<String, LinkedHashSet<String>> navSubs, Set<String> documents,
            Map<String, Map<String, TypedRefusal>> refused) {
        inner.putIfAbsent(path, ni.classFqn());
'''),
('''                collectLeaves(top, path + "." + pe.getKey(), sub, rowVar, subs, inner, poisoned,
                        pathClasses, navSubs, documents);
                continue;
            }
''','''                collectLeaves(top, path + "." + pe.getKey(), sub, rowVar, subs, inner, poisoned,
                        pathClasses, navSubs, documents, refused);
                continue;
            }
            if (v instanceof TypedRefusal refusal && refusal.unsupported()) {
                refused.computeIfAbsent(path, k -> new LinkedHashMap<>()).putIfAbsent(pe.getKey(), refusal);
                continue;
            }
'''),
('''        for (String k : emb.inner().keySet()) {
            if (k.startsWith(path + ".") && k.indexOf('.', path.length() + 1) < 0) {
                fields.put(k.substring(path.length() + 1), rebuildCtor(k, emb, row));
            }
        }
''','''        for (String k : emb.inner().keySet()) {
            if (k.startsWith(path + ".") && k.indexOf('.', path.length() + 1) < 0) {
                fields.put(k.substring(path.length() + 1), rebuildCtor(k, emb, row));
            }
        }
        fields.putAll(emb.refused().getOrDefault(path, Map.of()));
'''),
])
