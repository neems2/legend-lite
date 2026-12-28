import sys,re
R='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
def edit(f, pairs):
    p=R+f; s=open(p).read()
    for i,(old,new) in enumerate(pairs):
        if s.count(old)!=1: sys.exit(f"{f} #{i}: {s.count(old)} matches: {old[:110]!r}")
        s=s.replace(old,new)
    open(p,'w').write(s)
def unimport(f,names):
    p=R+f; s=open(p).read()
    for n in names:
        l=f"import {n};\n"
        if s.count(l)!=1: sys.exit(f"{f}: {n}")
        s=s.replace(l,'')
    open(p,'w').write(s)
edit('Pipeline.java',[
('''    /** The properties navigated through routes ({@link Routes}): one navigation each, which carries them all. */
    final Map<String, Routes.Several> routes = new HashMap<>();
''',''),
('import java.util.HashMap;\n',''),
])
unimport('Pipeline.java',['com.legend.compiler.spec.SetNodes'])
unimport('UnionSynthesis.java',['com.legend.compiler.SynthFqn','com.legend.model.AssociationMapping','com.legend.model.JoinChainElement'])
unimport('SetWalk.java',['com.legend.model.AssociationDefinition','com.legend.model.AssociationMapping','com.legend.model.AssociationPropertyMapping'])
unimport('ResolvedMapping.java',['com.legend.model.PropertyMapping'])
unimport('MappingClosures.java',['com.legend.model.AssociationDefinition','com.legend.model.AssociationMapping','com.legend.model.AssociationPropertyMapping','com.legend.model.PropertyMapping'])
unimport('MappingReferences.java',['com.legend.model.FilterPointer','java.util.ArrayList','java.util.LinkedHashMap','java.util.LinkedHashSet'])
edit('JoinChainEmission.java',[
('''        walkChain(p, ResolvedSet.chain(hops, chainDb, propName, mainDb, model, md), propName, null, mainDb,
                mainTable, model, md, false, null, false);
    }
''','''        walkChain(p, ResolvedSet.chain(hops, chainDb, propName, mainDb, model, md), propName, null, mainDb,
                mainTable, model, md, false);
    }

    /**
     * Where a chain that ends at a class goes, for the navigation written there. {@code type}: what the class of the
     * line declares its property to hold. {@code pin}: the set the line names, null where it names none.
     * {@code several}: the property's routes, null where it needs none.
     */
    record Navigated(@com.legend.base.Nullable TypeExpression type, ResolvedSet.@com.legend.base.Nullable Pin pin,
            Routes.@com.legend.base.Nullable Several several) {
    }
'''),
('''     * One join chain, walked once: a hop the chain could not resolve is refused where the walk reaches it. Where
     * {@code fromTable}, each hop is held to legend-pure's rule that its join reads
     * the table the chain has reached, while the chain runs through tables only: a property mapping's own chain
     * (its validator, {@code JoinTreeNodeValidation}), one inside a function and a class mapping's filter's (its
     * processor, {@code RelationalOperationElementProcessor.findAliasForJoinTreeNode}); not a {@code ~groupBy}
     * key's. With a pipeline, each hop is landed and written into it; with none the walk only decides, and a gap of
     * lite's ends the rule for this chain, never the walk. {@code declaredType}: what the class of the line
     * declares the property {@code propName} to hold, read where the chain ends at a class, by a navigation there;
     * {@code pin}: the set the line names, null where it names none.
     */
    static void walkChain(@com.legend.base.Nullable Pipeline pipeline, ResolvedSet.Chain chain,
            @com.legend.base.Nullable String propName,
            @com.legend.base.Nullable TypeExpression declaredType, @com.legend.base.Nullable String mainDb,
            @com.legend.base.Nullable String mainTable, ModelBuilder model,
            @com.legend.base.Nullable ResolvedMapping md, boolean classTypedTerminus,
            ResolvedSet.@com.legend.base.Nullable Pin pin, boolean fromTable) {
        // a CLASS-TYPED chain is a mapping's; the view lift (E.5) emits
        // physical hops only and carries no mapping
        ResolvedMapping owner = classTypedTerminus
                ? Objects.requireNonNull(md, "class-typed join chain without its mapping") : md;
        String targetClassFqn = null;
        List<JoinChainElement> hops = chain.written();
        // the hops the pipeline carries: all of them; the first alone where the property's routes part before their
        // last, each joining the rest of its chain inside itself
        int carried = hops.size();
        if (pipeline != null && classTypedTerminus && propName != null) {
            Pipeline p = pipeline;
            // a class-typed property ALWAYS ends in a navigate (legacy routes
            // as composition, §11 A15): its target resolves under the QUERIED
            // mapping at demand — a class no closure maps is loud there, never
            // a dropped PM or a physical sub-row
            targetClassFqn = classTypedTarget(declaredType, model);
            Routes.Several several = p.routes.get(propName);
            if (targetClassFqn != null && pin != null && pin.landing() != null
                    && (several == null || several.routes().size() == 1)) {
                // the navigation's rows are the named set's own, through no route
                targetClassFqn = pin.landing();
                p.routes.remove(propName);
            } else if (targetClassFqn != null && several != null && several.parted()) {
                carried = Math.min(1, carried);
            }
        }
''','''     * One join chain, walked once: a hop the chain could not resolve is refused where the walk reaches it. Where
     * {@code fromTable}, each hop is held to legend-pure's rule that its join reads the table the chain has reached,
     * while the chain runs through tables only: a property mapping's own chain (its validator,
     * {@code JoinTreeNodeValidation}), one inside a function and a class mapping's filter's (its processor,
     * {@code RelationalOperationElementProcessor.findAliasForJoinTreeNode}); not a {@code ~groupBy} key's. With a
     * pipeline, each hop is landed and written into it, the last a navigation where the chain ends at a class
     * ({@code navigated}, null where it ends at a table); with none the walk only decides, and a gap of lite's ends
     * the rule for this chain, never the walk.
     */
    static void walkChain(@com.legend.base.Nullable Pipeline pipeline, ResolvedSet.Chain chain,
            @com.legend.base.Nullable String propName, @com.legend.base.Nullable Navigated navigated,
            @com.legend.base.Nullable String mainDb, @com.legend.base.Nullable String mainTable, ModelBuilder model,
            @com.legend.base.Nullable ResolvedMapping md, boolean fromTable) {
        String targetClassFqn = null;
        ResolvedSet.Pin pin = navigated == null ? null : navigated.pin();
        Routes.Several several = navigated == null ? null : navigated.several();
        List<JoinChainElement> hops = chain.written();
        // the hops the pipeline carries: all of them; the first alone where the property's routes part before their
        // last, each joining the rest of its chain inside itself
        int carried = hops.size();
        if (navigated != null) {
            // a class-typed property ALWAYS ends in a navigate (legacy routes
            // as composition, §11 A15): its target resolves under the QUERIED
            // mapping at demand — a class no closure maps is loud there, never
            // a dropped PM or a physical sub-row
            targetClassFqn = classTypedTarget(navigated.type(), model);
            if (targetClassFqn != null && pin != null && pin.landing() != null
                    && (several == null || several.routes().size() == 1)) {
                // the navigation's rows are the named set's own, through no route
                targetClassFqn = pin.landing();
                several = null;
            } else if (targetClassFqn != null && several != null && several.parted()) {
                carried = Math.min(1, carried);
            }
        }
'''),
('''                        viewTarget, targetClassFqn, hopDb, model, Objects.requireNonNull(owner));
''','''                        viewTarget, targetClassFqn, hopDb, model, Objects.requireNonNull(md));
'''),
('''                Routes.Several several = propName == null ? null : p.routes.get(propName);
                if (several != null) {
''','''                if (several != null) {
'''),
('''                                    propName, prevTable, prevAlias, setTable, s, t, model,
                                    Objects.requireNonNull(owner)))));
''','''                                    propName, prevTable, prevAlias, setTable, s, t, model,
                                    Objects.requireNonNull(md)))));
'''),
])
edit('SetWalk.java',[
('''        JoinChainEmission.walkChain(null, chain, property, null, main == null ? null : main.database(),
                main == null ? null : MappingNormalizer.canonicalTable(main.table()), model, md, false, null, true);
''','''        JoinChainEmission.walkChain(null, chain, property, null, main == null ? null : main.database(),
                main == null ? null : MappingNormalizer.canonicalTable(main.table()), model, md, true);
'''),
('''            JoinChainEmission.walkChain(null, java.util.Objects.requireNonNull(tree.throughFilter()), null, null,
                    mainDb, main == null ? null : main.table(), model, md, false, null, true);
''','''            JoinChainEmission.walkChain(null, java.util.Objects.requireNonNull(tree.throughFilter()), null, null,
                    mainDb, main == null ? null : main.table(), model, md, true);
'''),
('''            JoinChainEmission.walkChain(p, java.util.Objects.requireNonNull(tree.throughFilter()), null,
                    null, mainDb, mainTable, model, md, false, null, false);
''','''            JoinChainEmission.walkChain(p, java.util.Objects.requireNonNull(tree.throughFilter()), null,
                    null, mainDb, mainTable, model, md, false);
'''),
('''            JoinChainEmission.walkChain(p, chain, null, null, mainDb, mainTable, model, md, false, null, held);
''','''            JoinChainEmission.walkChain(p, chain, null, null, mainDb, mainTable, model, md, held);
'''),
('''     * splice that returns to itself is refused here. With a pipeline, where the ones it reads go is written into it.
     * Null where a property is routed under two owners, a gap of lite's: nothing is built past it, and nothing
     * more of this set is decided.
     */
''','''     * splice that returns to itself is refused here. Null where a property is routed under two owners, a gap of
     * lite's: nothing is built past it, and nothing more of this set is decided.
     */
'''),
('''        p.routes.putAll(read.several());
        return written;
    }
''','''        return written;
    }
'''),
('''            case PropertyMapping.Join j -> JoinChainEmission.walkChain(
                    p != null && tree.routes().dropped().containsKey(j.propertyName()) ? null : p,
                    java.util.Objects.requireNonNull(line.chain()), j.propertyName(), type(declared, at), mainDb,
                    mainTable, model, md, true, line.pin(),
                    held(routes) && !routes.properties().contains(j.propertyName()) && !associationLine(j));
            case PropertyMapping.JoinTerminalColumn jtc -> JoinChainEmission.walkChain(p,
                    java.util.Objects.requireNonNull(line.chain()), null, null, mainDb, mainTable, model, md, false,
                    null, held(routes));
''','''            case PropertyMapping.Join j -> {
                Pipeline into = p != null && tree.routes().dropped().containsKey(j.propertyName()) ? null : p;
                JoinChainEmission.walkChain(into, java.util.Objects.requireNonNull(line.chain()), j.propertyName(),
                        into == null ? null : navigated(j.propertyName(), line, type(declared, at)), mainDb,
                        mainTable, model, md,
                        held(routes) && !routes.properties().contains(j.propertyName()) && !associationLine(j));
            }
            case PropertyMapping.JoinTerminalColumn jtc -> JoinChainEmission.walkChain(p,
                    java.util.Objects.requireNonNull(line.chain()), null, null, mainDb, mainTable, model, md,
                    held(routes));
'''),
('''        JoinChainEmission.walkChain(p, java.util.Objects.requireNonNull(line.chain()), oe.propertyName(), nr,
                mainDb, mainTable, model, md, true, line.pin(),
                held(routes) && !routes.properties().contains(oe.propertyName()) && targetMapped);
''','''        JoinChainEmission.walkChain(p, java.util.Objects.requireNonNull(line.chain()), oe.propertyName(),
                p == null ? null : navigated(oe.propertyName(), line, nr), mainDb, mainTable, model, md,
                held(routes) && !routes.properties().contains(oe.propertyName()) && targetMapped);
'''),
('''    /** Whether a chain is held to legend-pure's rule that each hop reads the table the chain has reached: a line the
''','''    /** Where the chain of {@code line}, a line of {@code property} that its class declares to hold {@code type},
     *  goes. */
    private JoinChainEmission.Navigated navigated(String property, ResolvedSet.Line line,
            @com.legend.base.Nullable TypeExpression type) {
        return new JoinChainEmission.Navigated(type, line.pin(), tree.routes().several().get(property));
    }

    /** Whether a chain is held to legend-pure's rule that each hop reads the table the chain has reached: a line the
'''),
])
edit('ResolvedSet.java',[
('''     * {@code subs}: the same of the lines under it, one for each it holds: a block's, a spliced set's, a mapping-local property's body. {@code decode}: the enumeration mapping
     * an enumerated line is read through, or why it has none; null for any other line, and for a reference by the
     * property's type under a class the model lacks. {@code splice}: the set an Inline line splices.
''','''     * {@code subs}: the same of the lines under it, one for each it holds: a block's, a spliced set's, a
     * mapping-local property's body. {@code decode}: the enumeration mapping an enumerated line is read through, or
     * why it has none; null for any other line, and for a reference by the property's type under a class the model
     * lacks. {@code splice}: the set an Inline line splices.
'''),
])
edit('UnionSynthesis.java',[
('''/**
 * Union/inheritance operation-mapping synthesis: member-set concatenation, route classification, nav lifts and inbound route keys. Split from MappingNormalizer (the Doors split).
 */
final class UnionSynthesis {

    private UnionSynthesis() {}


    /** THE STACK''','''
/** An operation set's function, a union's or an inheritance's, and the member sets it stacks. */
final class UnionSynthesis {

    private UnionSynthesis() {}

    /** THE STACK'''),
('''                        && j.targetSetId() != null ? j.targetSetId() : "");
    }


    /** Routed (set-pinned) Join PMs, DESCENDING into embedded bodies with
     * the owner class threaded (ledger cluster 66 — the flat scan left
     * unionRoutes blind to bridge(employees[set1], employees[set2])
     * declared inside an embedded block). ONE owner per property name so
''','''                        && j.targetSetId() != null ? j.targetSetId() : "");
    }

    /** Routed (set-pinned) Join PMs, DESCENDING into embedded bodies with
     * the owner class threaded (ledger cluster 66). ONE owner per property name so
'''),
('''        }
        return members;
    }


    /** The engine's leaf-most-root member selection''','''        }
        return members;
    }

    /** The engine's leaf-most-root member selection'''),
('''            }
        }
    }



    /**
     * THE TABLE KEY OF A SINGLE-TABLE''','''            }
        }
    }

    /**
     * THE TABLE KEY OF A SINGLE-TABLE'''),
('''     * hops but the FIRST, reversed), each joined inside the member
     * thread. The route key the navigate reads is the FIRST hop's
     * landing-table columns, exposed under the PROPERTY-SCOPED suffixed
     * name ({@code col__prop_ord} — deterministic on BOTH the emission
     * and registration sides, and collision-free across a member's
     * chains) off the last emitted mid alias — the exact mirror of
     * {@link #liftMidSteps} for outbound lifts.
     */
''','''     * hops but the FIRST, reversed), each joined inside the member
     * thread. The first hop's condition reads the last mid's row.
     */
'''),
('''            SetNode.Lambda cond) {
    }


    /**
     * The union's OWN shared table keys''','''            SetNode.Lambda cond) {
    }

    /**
     * The union's OWN shared table keys'''),
])
