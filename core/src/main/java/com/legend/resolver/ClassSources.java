package com.legend.resolver;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.CompiledFunction;
import com.legend.compiler.spec.SpecCompiler;
import com.legend.compiler.spec.typed.TypedAccessPointRead;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedNewInstance;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedUserCall;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.CatalogFeature;
import com.legend.error.MappingResolutionException;
import com.legend.error.NotImplementedException;
import com.legend.model.MappingDefinition;
import com.legend.model.MappingInclude;
import com.legend.model.Withheld;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
/**
 * Loads and memoizes {@link ClassSource}s: (mapping, class) &rarr; compiled
 * mapping body &rarr; split at the {@code map(row|^Class(...))} terminal.
 *
 * <p>Dispatch is by class within the active mapping (its own bindings, then
 * included mappings transitively). Multi-set-ID classes are loud until H5.
 * The body compiles through the shared {@link SpecCompiler} (every
 * synthesized body type-checks &mdash; the H1 census invariant), so a
 * terminal that is not a single-statement {@code map} over a
 * {@code ^Class(...)} lambda is a resolver-vs-normalizer CONTRACT violation
 * ({@code IllegalStateException}), not a user error.
 *
 * <p>Cycle policy (H3, per the plan): an association target already on the
 * {@code resolving} stack gets a SHALLOW instantiation; any other re-entry
 * throws with the cycle path printed. Never null-and-skip &mdash; V1's
 * silent-leak family. (In H2 loading never recurses; the guard is
 * structural insurance.)
 */
public final class ClassSources {

    private final ModelContext ctx;
    private final SpecCompiler specs;
    private final Map<Asked, ClassSource> memo = new LinkedHashMap<>();
    private final LinkedHashSet<Asked> resolving = new LinkedHashSet<>();

    /** What a source is asked for by. The context is part of it: a model-to-model set, a JSON connection and a
     *  constructed tree give the same class of the same mapping other rows in another context. */
    private record Asked(String mappingFqn, String classFqn, @com.legend.base.Nullable String setId,
            StoreResolver.Context context) {
    }

    /** The model context (H5 set-ID hint lookups ride it). */
    ModelContext ctx() {
        return ctx;
    }

    /** An association between two sets, one of them mapped in Pure at least, as one between the classes their rows
     *  are read from: {@code condition} is the mapping's own, each property of a Pure set written as its transform. */
    record SourceLink(com.legend.model.AssociationDefinition association, String owner, String property,
            com.legend.compiler.element.Property end, TypedLambda condition, ClassSource target) {}

    private final Map<String, SourceLink> sourceLinks = new LinkedHashMap<>();
    private final Map<List<Object>, SourceLink> linksAsked = new java.util.HashMap<>();

    /** The link asked for by {@code key}, made once. Its property is a name of its own on {@code owner}. */
    SourceLink sourceLink(List<Object> key, String owner, String property, String targetClass, Multiplicity many,
            com.legend.model.AssociationDefinition real, java.util.function.Supplier<TypedLambda> condition,
            java.util.function.Supplier<ClassSource> target) {
        SourceLink known = linksAsked.get(key);
        if (known != null) {
            return known;
        }
        String name = property;
        for (int n = 0; ctx.findProperty(owner, name).isPresent() || sourceLinks.containsKey(owner + "." + name); n++) {
            name = property + "_" + n;
        }
        var association = real.between(name, property, owner, targetClass);
        SourceLink link = new SourceLink(association, owner, name,
                new com.legend.compiler.element.Property.Stored(name, new Type.ClassType(targetClass), many),
                condition.get(), target.get());
        sourceLinks.put(owner + "." + name, link);
        linksAsked.put(key, link);
        return link;
    }

    private @com.legend.base.Nullable SourceLink sourceLink(String classFqn, String property) {
        if (sourceLinks.isEmpty()) {
            return null;
        }
        SourceLink own = sourceLinks.get(classFqn + "." + property);
        if (own != null) {
            return own;
        }
        for (SourceLink l : sourceLinks.values()) {
            if (l.property().equals(property) && ctx.isSubtype(classFqn, l.owner())) {
                return l;
            }
        }
        return null;
    }

    /** The link {@code association} is, null where it is the model's own. */
    @com.legend.base.Nullable SourceLink linkOf(com.legend.model.AssociationDefinition association) {
        for (SourceLink l : sourceLinks.values()) {
            if (l.association() == association) {
                return l;
            }
        }
        return null;
    }

    /** The association {@code property} of {@code classFqn} is an end of: a link's, or the model's. */
    java.util.Optional<com.legend.model.AssociationDefinition> associationOf(String classFqn, String property) {
        SourceLink link = sourceLink(classFqn, property);
        return link != null ? java.util.Optional.of(link.association()) : ctx.findAssociationOf(classFqn, property);
    }

    /** The property {@code name} of {@code classFqn}: a link's, or the model's. */
    java.util.Optional<com.legend.compiler.element.Property> propertyOf(String classFqn, String name) {
        SourceLink link = sourceLink(classFqn, name);
        return link != null ? java.util.Optional.of(link.end()) : ctx.findProperty(classFqn, name);
    }

    /** tree id -> (store table -> rows): the resolver's constructed
     * instances, read as inline rows under their tree's scope. */
    private java.util.function.Function<String, Map<String, List<List<String>>>>
            constructedRows = id -> Map.of();

    /** tree id -> the cells of its rows that are plan parameters, bound when the plan runs. */
    private java.util.function.Function<String, List<com.legend.plan.LazyRows.Parameter>>
            constructedParameters = id -> List.of();

    /** The model's and the mappings' code stamped as outside any store query as it is brought into a statement (its
     *  resolver's: {@link StampedCode}). */
    private final StampedCode outside;

    /** Serves each data product's access point the mappings' and the classes' code reads (its resolver's). */
    private final java.util.function.@com.legend.base.Nullable Consumer<TypedAccessPointRead> served;

    /** The classes this resolution made through a model-to-model mapping (the stamp's: a qualified property a graph
     *  fetch reads off such a class is the audience's own Java's, as its transforms are). */
    private final java.util.Set<String> composedClasses = new java.util.HashSet<>();
    /** The subclasses whose properties a source built here binds on a superclass's own rows, where nothing says which
     *  rows are the subclass's objects. */
    private final java.util.Set<String> castOnParentRows = new java.util.HashSet<>();

    void setConstructedRows(
            java.util.function.Function<String, Map<String, List<List<String>>>> rows,
            java.util.function.Function<String, List<com.legend.plan.LazyRows.Parameter>> parameters) {
        this.constructedRows = rows;
        this.constructedParameters = parameters;
    }

    /**
     * A class source UNDER A CONSTRUCTED SCOPE: the system store's table
     * leaves become inline relations of the tree's rows, typed with the
     * leaf's own row type (user ruling 2026-09-02: a query carries its own
     * constants; the system database is read-only after the graph's rows).
     * A table the tree has no rows for keeps its scan (a real element
     * inside a constructed tree reads the graph).
     */
    private ClassSource scoped(ClassSource built, String scope, StoreResolver.Context context) {
        Map<String, List<List<String>>> rows = constructedRows.apply(scope);
        ClassSource copy = new ClassSource(built.mappingFqn(), built.classFqn(), built.setId(),
                rows.isEmpty() ? built.pipeline()
                        : inlineStoreLeaves(built.pipeline(), rows, constructedParameters.apply(scope)),
                built.rowVar(), built.bindings(), built.rowType(),
                built.composedPrefix(), built.castGate(), built.merged(), context);
        // a stack's leaf registry follows its scoped copy
        stacks.alias(built, copy);
        return copy;
    }

    private static TypedSpec inlineStoreLeaves(TypedSpec n,
            Map<String, List<List<String>>> rows, List<com.legend.plan.LazyRows.Parameter> parameters) {
        if (n instanceof com.legend.compiler.spec.typed.TypedTableReference tr
                && com.legend.builtin.SystemMetamodel.STORE_FQN.equals(tr.store())) {
            String table = tr.table().substring(tr.table().lastIndexOf('.') + 1);
            List<List<String>> mine = rows.get(table);
            if (mine != null) {
                List<List<String>> cells = new ArrayList<>(mine.size());
                for (List<String> row : mine) {
                    List<String> r = new ArrayList<>(row.size());
                    for (String c : row) {
                        // the literal node copies rows null-rejecting: an
                        // absent fact is an empty cell, which a literal
                        // cell reads as NULL (Scalars.tdsCell; it was
                        // legend-engine's TDSNull text until 2026-11-15, D1.3)
                        r.add(c == null ? "" : c);
                    }
                    cells.add(r);
                }
                List<com.legend.compiler.spec.typed.TypedTds.Parameter> mineParameters = new ArrayList<>();
                for (com.legend.plan.LazyRows.Parameter p : parameters) {
                    if (p.table().equals(table)) {
                        mineParameters.add(new com.legend.compiler.spec.typed.TypedTds.Parameter(p.row(), p.column(),
                                p.name()));
                    }
                }
                return new com.legend.compiler.spec.typed.TypedTds(cells, tr.info(), mineParameters);
            }
            return n;
        }
        List<TypedSpec> kids = n.children();
        if (kids.isEmpty()) {
            return n;
        }
        List<TypedSpec> out = new ArrayList<>(kids.size());
        boolean changed = false;
        for (TypedSpec k : kids) {
            TypedSpec nk = inlineStoreLeaves(k, rows, parameters);
            changed |= nk != k;
            out.add(nk);
        }
        return changed ? n.withChildren(out) : n;
    }

    /** The stack builder (legacy routes as composition): an Operation
     * binding's source from its arms. */
    private final StackBuilder stacks;

    /** {@code outside}: the code stamped as outside any store query as it is brought into a statement (its resolver's,
     *  the planner's decision from the statement's shape, {@code planner.Placement}: {@code StampedCode.NONE} where the
     *  door's programs run whole in the store or the road plans no program's own code). {@code served}: its
     *  resolver's, too. */
    public ClassSources(ModelContext ctx, SpecCompiler specs, StampedCode outside,
            java.util.function.@com.legend.base.Nullable Consumer<TypedAccessPointRead> served) {
        this.ctx = Objects.requireNonNull(ctx, "ctx");
        this.specs = Objects.requireNonNull(specs, "specs");
        this.outside = Objects.requireNonNull(outside, "outside");
        this.served = served;
        this.stacks = new StackBuilder(ctx, this);
    }

    /** The leaf arms of a stack source (null for a non-stack source). */
    @com.legend.base.Nullable List<ClassSource> stackLeaves(ClassSource cs) {
        return stacks.leavesOf(cs);
    }

    /** A query's own filter on a class a model-to-model mapping makes, placed where the statement runs it. */
    TypedLambda placed(TypedLambda predicate) {
        return outside.filters()
                ? (TypedLambda) outsideStore(predicate) : predicate;
    }

    /** Whether this resolution made {@code classFqn} through a model-to-model mapping. */
    boolean madeByModelToModel(String classFqn) {
        return composedClasses.contains(classFqn);
    }

    /** The compiled body of a SYNTHESIZED function (unique FQN — derived
     * property bodies for graph-leaf inlining, task #78). Where this resolution stamps a model-to-model mapping's
     * transforms and has made a class through one, the body is stamped too: a graph fetch over such a mapping reads
     * its tree's qualified properties off the objects the mapping made, in the audience's own Java. */
    CompiledFunction compileSynthFn(String fqn) {
        CompiledFunction cf = compiled(fqn);
        return rowsAsTheirTables(outside.transforms() && !composedClasses.isEmpty() ? stamped(cf) : cf);
    }

    /** The compiled body of a class constraint's function, for a checked graph fetch: stamped where this resolution
     *  stamps constraints. */
    CompiledFunction compileConstraintFn(String fqn) {
        CompiledFunction cf = compiled(fqn);
        return rowsAsTheirTables(outside.constraints() ? stamped(cf) : cf);
    }

    private CompiledFunction compiled(String fqn) {
        List<TypedFunction> fns = ctx.findFunction(fqn);
        if (fns.size() != 1) {
            throw new IllegalStateException("resolver bug: synthesized"
                    + " function '" + fqn + "' has " + fns.size()
                    + " overloads; synthesized FQNs are unique");
        }
        return broughtIn(fns.get(0));
    }

    /** {@code fn}, a mapping's or a class's, compiled and brought into the statement: each data product's access point
     *  it reads served and inlined, and each call that picks the one value of a table answered by the table, as the
     *  statement's own are, before anything reads its shape. */
    private CompiledFunction broughtIn(TypedFunction fn) {
        CompiledFunction cf = specs.compile(fn);
        return new CompiledFunction(cf.signature(), cf.body().stream()
                .map(n -> served == null ? n : accessPointsInlined(n))
                .map(com.legend.compiler.spec.UserCallInliner::tablesPicked).toList());
    }

    private static CompiledFunction rowsAsTheirTables(CompiledFunction cf) {
        return new CompiledFunction(cf.signature(), cf.body().stream()
                .map(com.legend.compiler.spec.UserCallInliner::rowsAsTheirTables).toList());
    }

    private TypedSpec accessPointsInlined(TypedSpec n) {
        return n instanceof TypedAccessPointRead ? inlined(n) : n.mapChildren(this::accessPointsInlined);
    }

    /** {@code n}, a call to a function or an access point's read, inlined as the statement's own are. */
    private TypedSpec inlined(TypedSpec n) {
        return (served == null ? new com.legend.compiler.spec.UserCallInliner(specs)
                : new com.legend.compiler.spec.UserCallInliner(specs, null, served))
                .inlineBody(new ArrayList<>(List.of(n))).get(0);
    }

    private CompiledFunction stamped(CompiledFunction cf) {
        return new CompiledFunction(cf.signature(), cf.body().stream().map(this::outsideStore).toList());
    }

    /** {@code n} with every native call in it stamped as outside any store query, the code of each function it calls
     *  included: a call to a function is expanded here (the planner's own inliner), so that the calls of its body are
     *  stamped with it and no later expansion brings them in unstamped. */
    private TypedSpec outsideStore(TypedSpec n) {
        if (n instanceof TypedUserCall uc && uc.callee().body().isPresent()) {
            return com.legend.compiler.spec.edition.OutsideAStoreQuery.all(inlined(n), specs.ctx());
        }
        return com.legend.compiler.spec.edition.OutsideAStoreQuery.node(n.mapChildren(this::outsideStore), specs.ctx());
    }


    /**
     * The memoized extraction for {@code classFqn} under {@code mappingFqn}, read in {@code context}: the
     * {@link ClassSource#context()} of the source a target is fetched for, the query's own at a root. It names the
     * mapping a MODEL-TO-MODEL set reads its source class in ({@link #sourceMapping}) and the JSON connections;
     * {@code Context.NONE} restricts resolution to this mapping (+ includes).
     */
    ClassSource get(String mappingFqn, String classFqn, StoreResolver.Context context) {
        return get(mappingFqn, classFqn, null, context);
    }

    /** {@code setId} non-null = H5 SET-ID DISPATCH: the source of the set of that id under {@code mappingFqn}; the
     * class's root where no mapping there writes such a set, as where it is null. */
    ClassSource get(String mappingFqn, String classFqn,
            @com.legend.base.Nullable String setId, StoreResolver.Context asIs) {
        StoreResolver.Context context = asIs.ofSources();
        Asked asked = new Asked(mappingFqn, classFqn, setId, context);
        ClassSource cached = memo.get(asked);
        if (cached != null) {
            return cached;
        }
        MappingDefinition mapping = ctx.findMapping(mappingFqn).orElseThrow(() ->
                new MappingResolutionException(
                        "unknown mapping '" + mappingFqn + "'", mappingFqn));
        String subclass = setId == null ? null : subclassOfSet(mapping, classFqn, setId);
        if (subclass != null) {
            ClassSource read = asItsSuperclass(get(mappingFqn, subclass, setId, context), classFqn);
            memo.put(asked, read);
            return read;
        }
        MappingDefinition.ClassBinding set = findSet(mapping, classFqn, setId);
        // one source a set, asked for by its id or as its class's root
        Asked own = new Asked(mappingFqn, classFqn, set == null ? null : setIdOf(set), context);
        ClassSource source = memo.get(own);
        if (source == null) {
            source = built(own, mapping, set);
        }
        memo.put(asked, source);
        return source;
    }

    /** The subclass of {@code classFqn} whose set {@code setId} names, where it names none of the class's own: a
     *  property's line may name one, {@code owner[e]} with {@code owner} a Person and {@code e} an Employee's set. */
    private @com.legend.base.Nullable String subclassOfSet(MappingDefinition mapping, String classFqn, String setId) {
        if (writesSet(mapping, classFqn, setId)) {
            return null;
        }
        return ctx.subtree(classFqn).stream().filter(sub -> writesSet(mapping, sub, setId)).findFirst().orElse(null);
    }

    private boolean writesSet(MappingDefinition mapping, String classFqn, String setId) {
        return findBinding(mapping, classFqn, setId, new LinkedHashSet<>()) != null
                || withheld(mapping, classFqn, setId, new LinkedHashSet<>()).isPresent();
    }

    /** {@code set}, a set of a subclass of {@code classFqn}, read as {@code classFqn}'s: its rows, their properties by
     *  their own names, and by the names a cast to the subclass, or to a class between the two, reads them. */
    private ClassSource asItsSuperclass(ClassSource set, String classFqn) {
        Map<String, TypedSpec> bindings = new LinkedHashMap<>(set.bindings());
        java.util.Set<String> below = ctx.subtree(classFqn);
        for (String cast : below) {
            if (cast.equals(set.classFqn()) || ctx.subtree(cast).contains(set.classFqn())) {
                set.bindings().forEach((property, read) -> {
                    if (!com.legend.model.ClassMapping.isSubTypeColumn(property)) {
                        bindings.putIfAbsent(com.legend.model.ClassMapping.subTypeColumn(cast, property), read);
                    }
                });
            }
        }
        ClassSource read = new ClassSource(set.mappingFqn(), classFqn, set.setId(), set.pipeline(), set.rowVar(), bindings,
                set.rowType(), set.composedPrefix(), set.castGate(), set.merged(), set.context());
        stacks.alias(set, read);
        return read;
    }

    private ClassSource built(Asked key, MappingDefinition mapping,
            MappingDefinition.@com.legend.base.Nullable ClassBinding set) {
        if (!resolving.add(key)) {
            throw new IllegalStateException("resolver bug: class-source cycle "
                    + resolving + " -> " + key
                    + " (association targets mid-cycle must take the SHALLOW path)");
        }
        try {
            ClassSource built = inScope(mapping, key.classFqn(), set, key.context(), null);
            memo.put(key, built);
            return built;
        } finally {
            resolving.remove(key);
        }
    }

    /** {@link #build}, and the rows of the constructed tree {@code context} is in put in place of its tables. The
     *  sources it is built from are read outside the tree: their tables name what the set is. */
    private ClassSource inScope(MappingDefinition mapping, String classFqn,
            MappingDefinition.@com.legend.base.Nullable ClassBinding set, StoreResolver.Context context,
            @com.legend.base.Nullable ClassSource value) {
        String scope = context.constructedScope();
        ClassSource built = build(mapping, classFqn, set, context.withConstructedScope(null), value);
        return scope == null ? built : scoped(built, scope, context);
    }

    /** The set of {@code setId}, or the class's root where it is null and where no mapping writes such a set; null
     *  where the class has no binding. A set written and not realized is refused: its rows are not the root's. */
    private MappingDefinition.@com.legend.base.Nullable ClassBinding findSet(MappingDefinition mapping, String classFqn,
            @com.legend.base.Nullable String setId) {
        MappingDefinition.ClassBinding set = findBinding(mapping, classFqn, setId, new LinkedHashSet<>());
        if (set != null || setId == null) {
            return set;
        }
        MappingDefinition.ClassBinding root = findBinding(mapping, classFqn, new LinkedHashSet<>());
        // a union of mixed kinds has no binding: its class finds it, whatever its id; its members have theirs
        String mappingFqn = mapping.qualifiedName();
        List<String> mixed = root == null ? ctx.mixedUnionMembers(mappingFqn, classFqn) : null;
        java.util.Optional<Withheld> reason = mixed != null && !mixed.contains(setId) ? java.util.Optional.empty()
                : withheld(mapping, classFqn, setId, new LinkedHashSet<>());
        if (reason.isPresent() || mixed != null && mixed.contains(setId)) {
            throw Withheld.refusing(new MappingResolutionException("class '" + classFqn + "' set '" + setId
                    + "' is not mapped in mapping '" + mappingFqn + "'"
                    + reason.map(r -> " (" + r.reason() + ")").orElse(""), classFqn), reason.orElse(null));
        }
        return root;
    }

    /** Refuses the property {@code property} of an association whose line goes from the set {@code setId}, read off
     *  another set of its class: the line is not that set's, and both upstreams find no mapping of the property
     *  there. */
    void requireLinesOf(ClassSource source, String setId, String property) {
        MappingDefinition mapping = ctx.findMapping(source.mappingFqn()).orElse(null);
        if (mapping != null && !hasLinesOf(source, setId, mapping)) {
            throw new MappingResolutionException("property '" + property + "' of class '" + source.classFqn()
                    + "' is not mapped in set '" + source.setId() + "' of mapping '" + source.mappingFqn()
                    + "': its association maps it for set '" + setId + "'", source.classFqn());
        }
    }

    /** Whether {@code source} has the lines of the set {@code setId}: that set, one that extends it, or a union one of
     *  whose arms does. A source no set of the mapping gives, or a line's set it has not, is not judged. */
    private boolean hasLinesOf(ClassSource source, String setId, MappingDefinition mapping) {
        List<ClassSource> arms = stacks.leavesOf(source);
        if (arms != null) {
            return arms.stream().anyMatch(arm -> hasLinesOf(arm, setId, mapping));
        }
        if (setId.equals(source.setId())) {
            return true;
        }
        if (source.setId() == null
                || findBinding(mapping, source.classFqn(), setId, new LinkedHashSet<>()) == null) {
            return true;
        }
        MappingDefinition.ClassBinding set = findBinding(mapping, source.classFqn(), source.setId(),
                new LinkedHashSet<>());
        if (set == null) {
            return true;
        }
        java.util.Set<String> seen = new LinkedHashSet<>();
        for (String at = set.extendsSetId(); at != null && seen.add(at); ) {
            if (at.equals(setId)) {
                return true;
            }
            MappingDefinition.ClassBinding b = findBinding(mapping, source.classFqn(), at, new LinkedHashSet<>());
            at = b == null ? null : b.extendsSetId();
        }
        return false;
    }

    /** Why {@code mapping}, or one it includes, writes the set of {@code setId} and does not realize it. */
    private java.util.Optional<Withheld> withheld(MappingDefinition mapping, String classFqn, String setId,
            LinkedHashSet<String> visited) {
        java.util.Optional<Withheld> reason = ctx.mappingSetPoison(mapping.qualifiedName(), classFqn, setId);
        visited.add(mapping.qualifiedName());
        for (MappingInclude inc : mapping.includes()) {
            if (reason.isEmpty() && !visited.contains(inc.mappingPath())) {
                reason = ctx.findMapping(inc.mappingPath()).flatMap(m -> withheld(m, classFqn, setId, visited));
            }
        }
        return reason;
    }

    /**
     * MIXED-KIND UNION extent (route b, docs/XSTORE_LEG.md): each member
     * set resolves to its OWN ClassSource (Relational members compose as
     * ever; a Pure member's rows are its source's query) and the
     * STACK builder makes the union exactly as it makes an operation's:
     * the class's scalar properties per arm, every arm's own key, the
     * arms' class-typed steps lifted above the stack as routes.
     */
    private ClassSource mixedUnionSource(String mappingFqn, String classFqn,
            List<String> memberSetIds, StoreResolver.Context context) {
        MappingDefinition mapping = ctx.findMapping(mappingFqn).orElseThrow(() ->
                new MappingResolutionException("unknown mapping '" + mappingFqn + "'", mappingFqn));
        var optional = com.legend.compiler.element.type.Multiplicity.Bounded.ZERO_ONE;
        List<String> ordered = mixedArmOrder(mappingFqn, classFqn, memberSetIds);
        List<StackBuilder.Arm> arms = new ArrayList<>();
        for (String setId : ordered) {
            ClassSource m = get(mappingFqn, classFqn, setId, context);
            arms.add(new StackBuilder.Arm(m, StackBuilder.withoutNavSteps(m.pipeline()), null));
        }
        if (arms.isEmpty()) {
            throw new IllegalStateException("resolver bug: mixed union of '" + classFqn
                    + "' with no members");
        }
        // the arms' class-typed steps (a Relational member's pinned join) lift above the stack as routes —
        // the same keyed child union every operation's stack builds
        return stacks.stackOf(mappingFqn, classFqn, mapping, arms, context);
    }

    /**
     * THE ROUTED UNION SOURCE (legacy routes as composition, docs/LEGACY_
     * ROUTES_AS_COMPOSITION_2026_09_13.md §5): the target of a several-route
     * navigate, built from the routes the NAVIGATOR wrote — one arm per
     * route over that route's target set (its own function, resolved under
     * this mapping), each arm projecting the class's scalar properties by
     * the set's bindings plus the union-row keys: its own route's target
     * reads under the route's key names, a typed NULL for every other key.
     * The union never learned who navigates to it; the navigator composed
     * it. Same shape as {@link #mixedUnionSource}, keys from the routes.
     */
    ClassSource routedUnionSource(String mappingFqn, String classFqn,
            List<com.legend.compiler.spec.typed.TypedNavigate.Route> routes,
            StoreResolver.Context context) {
        // one source per (navigate step's routes, mapping, context): every
        // lookup for the step — materialization, substitution, predicates —
        // reads the same bindings
        Asked asked = new Asked(mappingFqn, classFqn, null, context);
        Map<Asked, ClassSource> perRoutes = routedSources.computeIfAbsent(routes,
                k -> new LinkedHashMap<>());
        ClassSource memo = perRoutes.get(asked);
        if (memo != null) {
            return memo;
        }
        ClassSource built = buildRoutedUnionSource(mappingFqn, classFqn, routes, context);
        perRoutes.put(asked, built);
        return built;
    }

    private final java.util.IdentityHashMap<List<com.legend.compiler.spec.typed.TypedNavigate.Route>,
            Map<Asked, ClassSource>> routedSources = new java.util.IdentityHashMap<>();

    /** The class at hop {@code upto} of {@code path}, navigations from {@code cs} by declared properties; null where
     *  a hop is not class-typed. */
    @com.legend.base.Nullable String classAtHop(ClassSource cs, List<String> path, int upto) {
        String cur = cs.classFqn();
        for (int i = 0; i < upto; i++) {
            var pr = propertyOf(cur, SyntheticHeads.realHead(path.get(i))).orElse(null);
            if (pr == null || !(pr.type() instanceof Type.ClassType ct)) {
                return null;
            }
            cur = ct.fqn();
        }
        return cur;
    }

    /** What the class at the end of {@code path}, navigations from {@code source}, is read through; null where one of
     *  them is no navigate step of the source it leaves. */
    @com.legend.base.Nullable ClassSource sourceAt(ClassSource source, List<String> path) {
        ClassSource at = source;
        for (String hop : path) {
            var steps = Pipelines.navSteps(at.pipeline());
            String alias = InnerDemand.navSlotAlias(at.bindings().get(SyntheticHeads.realHead(hop)), at.rowVar(),
                    steps.keySet());
            TypedNavigate step = alias == null ? null : steps.get(alias);
            if (step == null || !(step.target() instanceof TypedGetAll to) || !bindsTarget(at, step)) {
                return null;
            }
            at = stepTarget(at, to.classFqn(), step);
        }
        return at;
    }

    /**
     * The rows {@code step} itself goes to (legacy routes as
     * composition, design §8.2): a step that carries routes answers with
     * its routed union (built from the navigator's own routes, memoized per
     * step); a step without routes lands on the set its line goes to.
     * {@code source} is the class source whose pipeline holds the step: the
     * target is found in the source's mapping and read in the source's own context.
     */
    ClassSource stepTarget(ClassSource source, String classFqn,
            com.legend.compiler.spec.typed.@com.legend.base.Nullable TypedNavigate step) {
        String mappingFqn = source.mappingFqn();
        if (step != null && !step.routes().isEmpty()) {
            // the routed union is the STEP's target class's (its routes are
            // the navigator's, its rows carry every arm's subtype columns and
            // membership witness): a cast to a subclass reads the same union
            // — never a per-class union that would drop the other arms and
            // join the property twice (the single-table hierarchy golden)
            String cls = step.target() instanceof TypedGetAll ga ? ga.classFqn() : classFqn;
            return routedUnionSource(mappingFqn, cls, step.routes(), source.context());
        }
        return get(mappingFqn, classFqn, lineSet(step), source.context());
    }

    /** Whether the class {@code step}, a navigate step of {@code source}, goes to is bound where the step finds it. */
    boolean bindsTarget(ClassSource source, com.legend.compiler.spec.typed.TypedNavigate step) {
        return step.target() instanceof TypedGetAll ga && binds(source.mappingFqn(), ga.classFqn());
    }

    /** The id of the set an un-routed step's line goes to: the class the step navigates to has it, or
     *  a subclass. */
    static @com.legend.base.Nullable String lineSet(
            com.legend.compiler.spec.typed.@com.legend.base.Nullable TypedNavigate step) {
        return step != null && step.target() instanceof TypedGetAll all ? all.setId() : null;
    }

    /** The one union builder (the union heads fold their branches onto it). */
    StackBuilder stacks() {
        return stacks;
    }

    /** The navigate step {@code alias} names in {@code source}'s pipeline,
     * or null (a synthetic head the pipeline does not spell). */
    static com.legend.compiler.spec.typed.@com.legend.base.Nullable TypedNavigate stepOf(
            ClassSource source, String alias) {
        // the OUTERMOST step of that alias: a stack's lifted navigate above
        // its arms' own same-named steps inside the concatenate
        return Pipelines.outerNavSteps(source.pipeline()).get(alias);
    }

    private ClassSource buildRoutedUnionSource(String mappingFqn, String classFqn,
            List<com.legend.compiler.spec.typed.TypedNavigate.Route> routes,
            StoreResolver.Context context) {
        // one ARM per (route, leaf of the route's target): a route naming a
        // set's function is one leaf; a route naming a class extent that is
        // a STACK spreads over its leaves — each leaf projects the route's
        // target reads off its OWN row, a typed NULL where the leaf's row
        // lacks the column (the engine's un-routed thread never matches).
        // The leaf's pipeline rides RAW (its own slots materialize on
        // demand, as in every source); a route's mids re-root onto it. The
        // stack builder makes the union — the same one that makes an
        // operation's — so the arms' own navigations ride above it.
        MappingDefinition mapping = ctx.findMapping(mappingFqn).orElseThrow(() ->
                new MappingResolutionException("unknown mapping '" + mappingFqn + "'", mappingFqn));
        // R-target (the engine's receipt, docs/LEG2_STACK_AUDIT_2026_09_14.md):
        // several distinct pinned sets resolve to the target class's ROOT
        // under this mapping — a route to a set outside the root's leaves is
        // DEAD (its keys ride the row as typed NULLs so the navigator's
        // condition still types; no arm ever matches them)
        java.util.Set<String> pinned = new LinkedHashSet<>();
        for (var r : routes) {
            String sid = routeSetId(mapping, r.target());
            if (sid != null) {
                pinned.add(sid);
            }
        }
        java.util.Set<String> rootLeaves = pinned.size() > 1
                ? stacks.leafSetIds(mapping, classFqn) : null;
        List<StackBuilder.Arm> arms = new ArrayList<>();
        List<StackBuilder.Extra> deadKeys = new ArrayList<>();
        boolean merges = false;
        for (var r : routes) {
            String sid = routeSetId(mapping, r.target());
            if (rootLeaves != null && sid != null && !rootLeaves.contains(sid)) {
                Type.RelationType tRow = StackBuilder.rowOf(
                        r.cond().functionType().params().get(1).type());
                for (int k = 0; k < r.keyNames().size(); k++) {
                    Type kt = tRow == null ? null : StackBuilder.pathType(tRow, r.targetReads().get(k));
                    deadKeys.add(new StackBuilder.Extra(r.keyNames().get(k),
                            java.util.Objects.requireNonNull(kt, "a dead route's key types"),
                            new LinkedHashMap<>()));
                }
                continue;
            }
            ClassSource m = routeTarget(mappingFqn, classFqn, r.target(), context);
            merges |= m.merged();
            List<ClassSource> leaves = stacks.leavesOf(m);
            for (ClassSource leaf0 : leaves != null ? leaves : List.of(m)) {
                // a stack's registered leaves are its arms as built; the arm
                // of THIS union is that leaf read in the caller's context
                // (a constructed scope reads inline rows, not the store)
                ClassSource leaf = leaves == null ? leaf0
                        : get(mappingFqn, leaf0.classFqn(), leaf0.setId(), context);
                arms.add(new StackBuilder.Arm(leaf,
                        rebaseRows(r.rows(), StackBuilder.withoutNavSteps(leaf.pipeline())), r));
            }
        }
        if (arms.isEmpty()) {
            throw new MappingResolutionException("every route of a navigation into '" + classFqn
                    + "' pins a set outside the class's root under mapping '" + mappingFqn
                    + "'", classFqn);
        }
        ClassSource union = stacks.stackOf(mappingFqn, classFqn, mapping, arms, deadKeys, true, context);
        return merges ? stacks.merging(union) : union;
    }

    /** The set id a route's target names (its set's function), or null for
     * a class extent. */
    private @com.legend.base.Nullable String routeSetId(MappingDefinition mapping, TypedSpec target) {
        if (!(target instanceof com.legend.compiler.spec.typed.TypedUserCall uc)) {
            return null;
        }
        MappingDefinition.ClassBinding cb = findBindingByFunction(mapping,
                uc.callee().qualifiedName(), new LinkedHashSet<>());
        return cb == null ? null : setIdOf(cb);
    }

    /** The route's rows re-rooted: its base table reference (the set's main
     * table, as the navigator spelled it) replaced by the leaf's own
     * pipeline, so the mids the route joined ride the leaf's arm. Rows that
     * are a class extent (a lifted plain step) are the leaf itself. */
    private static TypedSpec rebaseRows(TypedSpec rows, TypedSpec base) {
        // the route's base relation — a table reference, the class extent
        // of a lifted plain step, or the inline rows a constructed scope
        // put in the table's place — IS the leaf's pipeline
        List<TypedSpec> kids = rows.children();
        if (kids.isEmpty() || rows instanceof TypedGetAll || viewProjection(rows)) {
            return base;
        }
        return StackBuilder.rechild0(rows, rebaseRows(kids.get(0), base));
    }

    /** A VIEW's projection as the navigator spelled it (a project straight
     * over a table reference): the leaf's own relation, replaced whole. */
    private static boolean viewProjection(TypedSpec rows) {
        return rows instanceof com.legend.compiler.spec.typed.TypedProject p
                && p.source() instanceof com.legend.compiler.spec.typed.TypedTableReference;
    }

    /** A route's target: the set's own FUNCTION (a user call — the binding
     * whose realizing function it is, under this mapping's closure), or a
     * class extent (class-level dispatch). */
    private ClassSource routeTarget(String mappingFqn, String classFqn, TypedSpec target,
            StoreResolver.Context context) {
        if (target instanceof com.legend.compiler.spec.typed.TypedUserCall uc) {
            MappingDefinition mapping = ctx.findMapping(mappingFqn).orElseThrow(() ->
                    new MappingResolutionException("unknown mapping '" + mappingFqn + "'",
                            mappingFqn));
            MappingDefinition.ClassBinding cb = findBindingByFunction(mapping,
                    uc.callee().qualifiedName(), new LinkedHashSet<>());
            if (cb == null) {
                throw new MappingResolutionException("route target '"
                        + uc.callee().qualifiedName() + "' is not a set's function in"
                        + " mapping '" + mappingFqn + "' or its includes", classFqn);
            }
            return get(mappingFqn, cb.classFqn(), setIdOf(cb), context);
        }
        if (target instanceof com.legend.compiler.spec.typed.TypedGetAll ga) {
            return get(mappingFqn, ga.classFqn(), ga.setId(), context);
        }
        throw new NotImplementedException("route target must be a set's function or a"
                + " class extent, got " + target.getClass().getSimpleName());
    }

    /** The binding realized by {@code functionFqn}: this mapping's own, else
     * an include's, depth-first. */
    /** The binding whose set id is {@code setId} — a set's own id, or the
     * class-derived id of a class-level set (the normalizer's one id rule)
     * — under the mapping's closure: own bindings first, then the includes.
     * Set ids are unique across a closure (the engine rejects duplicates),
     * so the first match is the answer. */
    MappingDefinition.@com.legend.base.Nullable ClassBinding findBindingBySetId(
            MappingDefinition mapping, String setId, java.util.Set<String> seen) {
        if (!seen.add(mapping.qualifiedName())) {
            return null;
        }
        MappingDefinition.ClassBinding own = mapping.bindings().withSetId(setId);
        if (own != null) {
            return own;
        }
        for (MappingInclude inc : mapping.includes()) {
            MappingDefinition included = ctx.findMapping(inc.mappingPath()).orElse(null);
            if (included == null) {
                continue;
            }
            MappingDefinition.ClassBinding found = findBindingBySetId(included, setId, seen);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** A binding's set id — {@link com.legend.model.SetId}, the one rule. */
    static String setIdOf(MappingDefinition.ClassBinding cb) {
        return com.legend.model.SetId.of(cb);
    }

    MappingDefinition.@com.legend.base.Nullable ClassBinding findBindingByFunction(
            MappingDefinition mapping, String functionFqn, java.util.Set<String> seen) {
        if (!seen.add(mapping.qualifiedName())) {
            return null;
        }
        MappingDefinition.ClassBinding own = mapping.bindings().realizedBy(functionFqn);
        if (own != null) {
            return own;
        }
        for (MappingInclude inc : mapping.includes()) {
            MappingDefinition included = ctx.findMapping(inc.mappingPath()).orElse(null);
            if (included == null) {
                continue;
            }
            MappingDefinition.ClassBinding found = findBindingByFunction(included, functionFqn, seen);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** A member of a union: its set, the class that maps, and the properties it maps. */
    record Member(String classFqn, String setId, boolean pure, java.util.Set<String> maps) {}

    /** The members of the union {@code classFqn} is mapped by in {@code context}, in the union's order; null where it
     *  is mapped by one set, or by a union with none mapped in Pure. */
    @com.legend.base.Nullable List<Member> unionWithPure(String classFqn, StoreResolver.Context context,
            java.util.function.BiFunction<StoreResolver.Context, String, String> dispatch) {
        if (context.isNone()) {
            return null;
        }
        String mapping;
        try {
            mapping = dispatch.apply(context, classFqn);
        } catch (MappingResolutionException unmapped) {
            return null;   // whatever reads the class says so
        }
        return unionIn(mapping, classFqn, context);
    }

    @com.legend.base.Nullable List<Member> unionIn(String mapping, String classFqn, StoreResolver.Context context) {
        MappingDefinition in = ctx.findMapping(mapping).orElse(null);
        List<String> ids = in == null || findBinding(in, classFqn, new LinkedHashSet<>()) != null ? null
                : in.withIncludes(ctx::findMapping).stream().map(m -> ctx.mixedUnionMembers(m.qualifiedName(), classFqn))
                        .filter(Objects::nonNull).findFirst().orElse(null);
        if (ids == null) {
            return null;
        }
        List<Member> out = new ArrayList<>();
        for (boolean pure : new boolean[] {false, true}) {   // the relational members first, as they are today
            for (String id : ids) {
                MappingDefinition.ClassBinding set = com.legend.compiler.element.MappingIncludes.bindings(ctx,
                        Objects.requireNonNull(in)).stream()
                        .filter(b -> id.equals(setIdOf(b))).findFirst().orElseThrow(() -> new NotImplementedException(
                                com.legend.error.CatalogFeature.M2M_NESTED_SET, "the union that maps '" + classFqn
                                        + "' in '" + mapping + "' names the set '" + id + "', which no mapping there"
                                        + " writes"));
                if (set instanceof MappingDefinition.ClassBinding.Pure == pure) {
                    PureSet p = pure ? pureSet(mapping, set.classFqn(), id, context) : null;
                    out.add(new Member(set.classFqn(), id, p != null, p != null ? p.ctor().properties().keySet()
                            : get(mapping, set.classFqn(), id, context).bindings().keySet()));
                }
            }
        }
        return out;
    }


    /** The key of what the objects of the set {@code setId} are made of, each column by the name an object reads it
     *  by; none where that has no key. */
    Map<String, ExprType> keyOf(String mapping, String classFqn, @com.legend.base.Nullable String setId,
            StoreResolver.Context context) {
        PureSet set = pureSet(mapping, classFqn, setId, context);
        if (set != null) {
            return keyOf(set, context);
        }
        Map<String, ExprType> key = new LinkedHashMap<>();
        get(mapping, classFqn, setId, context).bindings().forEach((name, read) -> {
            if (com.legend.model.ClassMapping.isPrimaryKeyBinding(name)) {
                key.put(name, read.info());
            }
        });
        return key;
    }

    /** What the objects {@code set} maps from are told apart by. */
    Map<String, ExprType> keyOf(PureSet set, StoreResolver.Context context) {
        String from = set.from().fqn();
        StoreResolver.Context in = contextOf(set, context);
        if (in == null) {
            return Map.of();   // a JSON document's objects have none
        }
        String next = dispatch(in, from);
        return unionIn(next, from, in) != null ? Map.of() : keyOf(next, from, null, in);
    }

    /** The members of the union {@code classFqn} is mapped by that make an object of one of {@code value}: those
     *  that map from its class. Null where the class is no union; a union with a member that cannot make one of it is
     *  refused. */
    @com.legend.base.Nullable List<PureSet> unionMembersOf(String mapping, String classFqn, String value,
            StoreResolver.Context context) {
        List<Member> members = unionIn(mapping, classFqn, context);
        if (members == null) {
            return null;
        }
        List<PureSet> sets = new ArrayList<>();
        for (Member m : members) {
            PureSet set = m.pure() ? pureSet(mapping, m.classFqn(), m.setId(), context) : null;
            if (set != null && ctx.isSubtype(value, set.from().fqn())) {
                sets.add(set);
            } else if (set == null || ctx.isSubtype(set.from().fqn(), value)) {
                throw unionRefused(classFqn, "is given an object, and has a member that is " + (set == null
                        ? "relational" : "mapped from a subclass of the object's"));
            }
        }
        if (sets.isEmpty()) {
            throw unionRefused(classFqn, "is given an object none of its members maps from");
        }
        return sets;
    }

    /** {@code sets}, the members of a union that make an object of one value, as one set: each keeps other objects
     *  than the rest, so the set's ~filter is any of theirs and each line is that of the member that keeps the
     *  object. Null where two of them may keep the same object. */
    @com.legend.base.Nullable PureSet asOne(String mapping, String classFqn, List<PureSet> sets) {
        if (sets.size() == 1) {
            return sets.get(0);
        }
        PureSet one = sets.get(0);
        TypedVariable src = new TypedVariable(one.srcVar(), ExprType.one(one.from()));
        List<TypedSpec> keeps = new ArrayList<>();
        for (PureSet set : sets) {
            if (!(set.extent() instanceof TypedFilter f) || !(f.source() instanceof TypedGetAll all)
                    || !(sets.get(0).extent() instanceof TypedFilter g) || !all.equals(g.source())) {
                return null;
            }
            keeps.add(com.legend.compiler.spec.typed.TypedSubst.apply(f.predicate().body().get(0),
                    Map.of(f.predicate().parameters().get(0), src)));
        }
        for (int i = 0; i < keeps.size(); i++) {
            for (int j = i + 1; j < keeps.size(); j++) {
                if (!apart(keeps.get(i), keeps.get(j))) {
                    return null;
                }
            }
        }
        java.util.Set<String> names = new LinkedHashSet<>();
        sets.forEach(set -> names.addAll(set.ctor().properties().keySet()));
        Map<String, TypedSpec> lines = new LinkedHashMap<>();
        for (String property : names) {
            List<TypedSpec> each = new ArrayList<>();
            for (PureSet set : sets) {
                TypedSpec line = set.ctor().properties().get(property);
                each.add(line == null ? null : com.legend.compiler.spec.typed.TypedSubst.apply(line,
                        Map.of(set.srcVar(), src)));
            }
            lines.put(property, chosen(classFqn, property, each, keeps));
        }
        TypedFilter first = (TypedFilter) one.extent();
        TypedSpec any = null;
        var or = ctx.findFunction("meta::pure::functions::boolean::or").stream()
                .filter(f -> f.parameters().size() == 2).findFirst().orElseThrow();
        for (TypedSpec k : keeps) {
            any = any == null ? k : new com.legend.compiler.spec.typed.TypedNativeCall(or, List.of(any, k),
                    ExprType.one(Type.Primitive.BOOLEAN));
        }
        TypedLambda kept = new TypedLambda(List.of(one.srcVar()), List.of(Objects.requireNonNull(any)),
                first.predicate().info(), first.predicate().quoted());
        return new PureSet(mapping, classFqn, null, new TypedFilter(first.source(), kept, first.info(), first.stamp()),
                one.srcVar(), new TypedNewInstance(classFqn, lines, one.ctor().info(), one.ctor().evaluation()),
                one.from(), one.versions());
    }

    /** {@code sets}, members of a union that may keep the same object, as one set over objects that say which of them
     *  keeps each ({@link SyntheticHeads#BRANCH}): a line is that member's. */
    PureSet byBranch(String mapping, String classFqn, List<PureSet> sets) {
        PureSet one = sets.get(0);
        TypedVariable src = new TypedVariable(one.srcVar(), ExprType.one(one.from()));
        java.util.Set<String> names = new LinkedHashSet<>();
        sets.forEach(set -> names.addAll(set.ctor().properties().keySet()));
        Map<String, TypedSpec> lines = new LinkedHashMap<>();
        for (String property : names) {
            List<TypedSpec> each = new ArrayList<>();
            for (PureSet set : sets) {
                TypedSpec line = set.ctor().properties().get(property);
                each.add(line == null ? null : com.legend.compiler.spec.typed.TypedSubst.apply(line,
                        Map.of(set.srcVar(), src)));
            }
            lines.put(property, ofItsBranch(classFqn, property, each, src));
        }
        TypedSpec all = one.extent();
        while (all instanceof TypedFilter f) {
            all = f.source();
        }
        return new PureSet(mapping, classFqn, null, all, one.srcVar(), new TypedNewInstance(classFqn, lines,
                one.ctor().info(), one.ctor().evaluation()), one.from(), one.versions());
    }

    /** The line of the member that {@code src} says keeps it; one line where all are the same. */
    private TypedSpec ofItsBranch(String classFqn, String property, List<TypedSpec> lines, TypedVariable src) {
        if (lines.stream().distinct().count() == 1) {
            return lines.get(0);
        }
        TypedSpec said = lines.stream().filter(Objects::nonNull).findFirst().orElseThrow();
        boolean each = true;
        for (TypedSpec line : lines) {
            if (line != null && (Type.asClassType(line.info().type()) instanceof Type.ClassType
                    || !(line.info().multiplicity() instanceof com.legend.compiler.element.type.Multiplicity.Bounded b
                            && b.isToOne()))) {
                return new com.legend.compiler.spec.typed.TypedRefusal(property, "", unionRefused(classFqn,
                        "is given an object, and its members write the object or list '" + property + "' differently"),
                        said.info());
            }
            each &= line != null && ((com.legend.compiler.element.type.Multiplicity.Bounded) line.info()
                    .multiplicity()).lower() > 0;
        }
        ExprType info = new ExprType(said.info().type(), each ? com.legend.compiler.element.type.Multiplicity.Bounded.ONE
                : com.legend.compiler.element.type.Multiplicity.Bounded.ZERO_ONE);
        var equal = ctx.findFunction("meta::pure::functions::boolean::equal").stream()
                .filter(f -> f.parameters().size() == 2).findFirst().orElseThrow();
        TypedSpec out = null;
        for (int i = lines.size() - 1; i >= 0; i--) {
            TypedSpec line = lines.get(i) != null ? lines.get(i)
                    : new com.legend.compiler.spec.typed.TypedCollection(List.of(), info);
            out = out == null ? line : new com.legend.compiler.spec.typed.TypedIf(
                    new com.legend.compiler.spec.typed.TypedNativeCall(equal, List.of(
                            new TypedPropertyAccess(src, SyntheticHeads.BRANCH, ExprType.one(Type.Primitive.INTEGER)),
                            new com.legend.compiler.spec.typed.TypedCInteger((long) i, ExprType.one(Type.Primitive.INTEGER))),
                            ExprType.one(Type.Primitive.BOOLEAN)), line, java.util.Optional.of(out), info);
        }
        return Objects.requireNonNull(out);
    }

    private static NotImplementedException unionRefused(String classFqn, String what) {
        return new NotImplementedException(com.legend.error.CatalogFeature.M2M_NESTED_SET, "the union that maps '"
                + classFqn + "' " + what + ", which is not supported yet");
    }

    /** The line of whichever of the members keeps the object; one line where all are the same. */
    private static TypedSpec chosen(String classFqn, String property, List<TypedSpec> lines, List<TypedSpec> keeps) {
        if (lines.stream().distinct().count() == 1) {
            return lines.get(0);
        }
        TypedSpec said = lines.stream().filter(Objects::nonNull).findFirst().orElseThrow();
        if (Type.asClassType(said.info().type()) instanceof Type.ClassType || lines.stream().anyMatch(l -> l != null
                && !(l.info().multiplicity() instanceof com.legend.compiler.element.type.Multiplicity.Bounded b
                        && b.isToOne()))) {
            return new com.legend.compiler.spec.typed.TypedRefusal(property, "", unionRefused(classFqn,
                    "is given an object, and its members write the object or list '" + property + "' differently"),
                    said.info());
        }
        ExprType info = new ExprType(said.info().type(),
                com.legend.compiler.element.type.Multiplicity.Bounded.ZERO_ONE);
        TypedSpec out = new com.legend.compiler.spec.typed.TypedCollection(List.of(), info);
        for (int i = lines.size() - 1; i >= 0; i--) {
            TypedSpec line = lines.get(i);
            if (line != null) {
                out = new com.legend.compiler.spec.typed.TypedIf(keeps.get(i), line, java.util.Optional.of(out), info);
            }
        }
        return out;
    }

    /** Whether no object can satisfy both: each asks one path to be another literal, or the two ask of the same
     *  values what cannot hold together. */
    private static boolean apart(TypedSpec a, TypedSpec b) {
        List<TypedSpec> of = new ArrayList<>();
        List<TypedSpec> and = new ArrayList<>();
        conjuncts(a, of);
        conjuncts(b, and);
        for (TypedSpec x : of) {
            for (TypedSpec y : and) {
                if (x instanceof com.legend.compiler.spec.typed.TypedNativeCall p
                        && y instanceof com.legend.compiler.spec.typed.TypedNativeCall q
                        && (anotherLiteral(p, q) || p.args().equals(q.args())
                                && (opposed(p.callee().id(), q.callee().id())
                                        || opposed(q.callee().id(), p.callee().id())))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean anotherLiteral(com.legend.compiler.spec.typed.TypedNativeCall p,
            com.legend.compiler.spec.typed.TypedNativeCall q) {
        return com.legend.builtin.Comparisons.EQUAL.contains(p.callee().id())
                && p.callee().id().equals(q.callee().id()) && p.args().size() == 2
                && p.args().get(0).equals(q.args().get(0)) && literal(p.args().get(1))
                && literal(q.args().get(1)) && !p.args().get(1).equals(q.args().get(1));
    }

    /** Whether {@code one} and {@code other}, asked of the same values, cannot both hold. */
    private static boolean opposed(com.legend.model.FunctionId one, com.legend.model.FunctionId other) {
        return com.legend.builtin.Comparisons.LESS_THAN.contains(one)
                        && (com.legend.builtin.Comparisons.GREATER_THAN_EQUAL.contains(other)
                                || com.legend.builtin.Comparisons.GREATER_THAN.contains(other)
                                || com.legend.builtin.Comparisons.EQUAL.contains(other))
                || com.legend.builtin.Comparisons.LESS_THAN_EQUAL.contains(one)
                        && com.legend.builtin.Comparisons.GREATER_THAN.contains(other)
                || com.legend.builtin.Comparisons.GREATER_THAN.contains(one)
                        && com.legend.builtin.Comparisons.EQUAL.contains(other)
                || com.legend.builtin.Pure.AT_COLLECTION_IS_EMPTY.contains(one)
                        && com.legend.builtin.Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(other);
    }

    private static boolean literal(TypedSpec n) {
        return n instanceof com.legend.compiler.spec.typed.TypedCString
                || n instanceof com.legend.compiler.spec.typed.TypedCInteger
                || n instanceof com.legend.compiler.spec.typed.TypedCBoolean
                || n instanceof com.legend.compiler.spec.typed.TypedEnumValue;
    }

    private static void conjuncts(TypedSpec n, List<TypedSpec> out) {
        if (n instanceof com.legend.compiler.spec.typed.TypedNativeCall c
                && com.legend.builtin.Pure.AT_BOOLEAN_AND.contains(c.callee().id())) {
            c.args().forEach(x -> conjuncts(x, out));
        } else {
            out.add(n);
        }
    }

    /** ARM ORDER = the engine's cross-store BATCH order: the relational
     * store's members first (declaration order within), the in-memory
     * (Pure) members after — both XStoreUnion fixture declaration orders
     * pin this. */
    private List<String> mixedArmOrder(String mappingFqn, String classFqn,
            List<String> memberSetIds) {
        MappingDefinition mdef = ctx.findMapping(mappingFqn).orElseThrow();
        List<String> ordered = new ArrayList<>();
        List<String> pureArms = new ArrayList<>();
        for (String memberId : memberSetIds) {
            MappingDefinition.ClassBinding mcb = findBinding(mdef, classFqn,
                    memberId, new LinkedHashSet<>());
            if (mcb instanceof MappingDefinition.ClassBinding.Pure) {
                pureArms.add(memberId);
            } else {
                ordered.add(memberId);
            }
        }
        ordered.addAll(pureArms);
        return ordered;
    }

    /**
     * THE MAPPING-SEAM WINDOW RULE: every window inside a class extent's
     * pipeline (a Relation {@code ~func} set — the only mapping kind whose
     * extent can carry one) is stamped as an extent boundary, so the
     * lowerer isolates its select and the query's operators over the
     * mapped class (its filter above all) land OUTSIDE it. The engine
     * treats the mapped relation as a non-mergeable view (corpus
     * testMappingWithWindowColumn: the rank counts every group member,
     * the class filter {@code age > 25} only drops rows); in plain
     * relation composition it folds the same predicate to WHERE under the
     * window (PCT testExtendFilterOutNull) — the fold rules keep that, and
     * this stamp is the resolver's decision the Fold contract names.
     * Structural walk over the whole extent (lambdas included: a window
     * nested in a correlated subquery of the extent is an extent fact too;
     * isolation is always sound).
     */
    private static TypedSpec sealExtentWindows(TypedSpec n) {
        TypedSpec rebuilt = n.mapChildren(ClassSources::sealExtentWindows);
        return switch (rebuilt) {
            case com.legend.compiler.spec.typed.TypedExtendWindow w -> w.withExtentBoundary();
            case com.legend.compiler.spec.typed.TypedExtendAgg a -> a.withExtentBoundary();
            default -> rebuilt;
        };
    }

    /**
     * The property names a relational set maps ITSELF (batch 68, the
     * engine rule): binding metadata stamped before the implicit
     * same-extent inheritance pre-pass merged an ancestor's mappings in.
     * Empty = no restriction — an explicit {@code extends} set carries its
     * parent's mappings by contract, a function-form or unknown binding
     * declares none.
     */
    java.util.Set<String> ownPropertiesOf(String mappingFqn, String classFqn,
            @com.legend.base.Nullable String setId) {
        MappingDefinition mapping = ctx.findMapping(mappingFqn).orElse(null);
        if (mapping == null) {
            return java.util.Set.of();
        }
        MappingDefinition.ClassBinding binding = setId != null
                ? findBinding(mapping, classFqn, setId, new LinkedHashSet<>())
                : null;
        if (binding == null) {
            binding = findBinding(mapping, classFqn, new LinkedHashSet<>());
        }
        if (binding instanceof MappingDefinition.ClassBinding.Relational r
                && r.extendsSetId() == null) {
            return new java.util.LinkedHashSet<>(r.declared().ownProperties());
        }
        return java.util.Set.of();
    }

    /** The row's PSEUDO-BINDINGS. SUBTYPE DISPATCH: a union/inheritance
     * synthesis carries class-qualified thread-local subtype columns
     * (ClassMapping.subTypeColumn contract) in its row — each is a binding
     * keyed by its own column name so subType(@Sub).prop reads dispatch
     * through the ordinary binding table (nav positions included: assocLeaf
     * resolves the synthetic leaf like any other). PRIMARY KEY
     * (ClassMapping.primaryKeyBinding): the declared ~primaryKey columns the
     * row carries, keyed by the D3 contract name — the element-reference
     * rule filters a metaclass extent on them (StoreResolver.elementRow);
     * never a property. */
    private static void pseudoBindings(Map<String, TypedSpec> bindings, Type.RelationType rowType,
            String rowVar, List<String> primaryKeyColumns) {
        for (Type.Column c : rowType.columns()) {
            if (com.legend.model.ClassMapping.isSubTypeColumn(c.name())) {
                bindings.put(c.name(), new TypedPropertyAccess(
                        new TypedVariable(rowVar, ExprType.one(rowType)),
                        c.name(), new ExprType(c.type(), c.multiplicity())));
            }
        }
        for (String pkCol : primaryKeyColumns) {
            for (Type.Column c : rowType.columns()) {
                if (c.name().equals(pkCol)) {
                    bindings.putIfAbsent(
                            com.legend.model.ClassMapping.primaryKeyBinding(pkCol),
                            new TypedPropertyAccess(
                                    new TypedVariable(rowVar, ExprType.one(rowType)),
                                    c.name(), new ExprType(c.type(), c.multiplicity())));
                }
            }
        }
    }

    /** Whether the set {@code context} reads {@code classFqn} by leaves the stored {@code property} out. */
    boolean leavesOut(String classFqn, String property, StoreResolver.Context context) {
        if (ctx.findAssociationOf(classFqn, property).isPresent()
                || !(ctx.findProperty(classFqn, property).orElse(null)
                        instanceof com.legend.compiler.element.Property.Stored)) {
            return false;
        }
        if (jsonConnection(classFqn, context) != null) {
            return false;   // a document's key that is not there is null
        }
        List<String> mappings = new ArrayList<>(chainOf(context));
        if (context.explicitMapping() != null) {
            mappings.add(context.explicitMapping());
        }
        if (context.runtimeFqn() != null) {
            ctx.findRuntime(context.runtimeFqn()).ifPresent(rt -> mappings.addAll(rt.mappings()));
        }
        if (mappings.stream().noneMatch(m -> binds(m, classFqn))) {
            return false;   // a class with no set of its own (embedded in its owner's) has what its owner maps
        }
        String mapping = dispatch(context, classFqn);
        if (ctx.findMapping(mapping).map(m -> findBinding(m, classFqn, new LinkedHashSet<>())).isEmpty()) {
            return false;   // no one set is the class's: the line a value is read by names its set
        }
        PureSet set = pureSet(mapping, classFqn, null, context);
        if (set != null) {
            return !set.ctor().properties().containsKey(property);
        }
        return !get(mapping, classFqn, null, context).bindings().containsKey(property);
    }

    /** Whether the one set {@code context} reads {@code classFqn} by reads {@code property}, a list of values,
     *  through a join: a row for each value. */
    boolean readThroughAJoin(String classFqn, String property, StoreResolver.Context context) {
        if (!(ctx.findProperty(classFqn, property).orElse(null)
                instanceof com.legend.compiler.element.Property.Stored p) || !p.multiplicity().isMany()
                || Type.asClassType(p.type()) instanceof Type.ClassType || jsonConnection(classFqn, context) != null) {
            return false;
        }
        String mapping = dispatch(context, classFqn);
        if (ctx.findMapping(mapping).map(m -> findBinding(m, classFqn, new LinkedHashSet<>())).isEmpty()
                || pureSet(mapping, classFqn, null, context) != null) {
            return false;
        }
        ClassSource rows = get(mapping, classFqn, null, context);
        return rows.bindings().containsKey(property) && !GraphEmission.heldByItsRow(rows, property);
    }

    /** Whether {@code transform} sums values of its source that may be none: Pure's sum of none is 0, the
     *  database's is no value. */
    boolean sumsWhatMayBeNone(PureSet set, TypedSpec transform, StoreResolver.Context context) {
        if (!sums(transform)) {
            return false;   // where the set's source is read is asked only of a line that sums
        }
        StoreResolver.Context in = contextOf(set, context);
        return sums(transform, set.srcVar(), in == null ? context : in);
    }

    private static boolean sums(TypedSpec transform) {
        return transform instanceof TypedNativeCall c && com.legend.builtin.Pure.AT_MATH_SUM.contains(c.callee().id())
                || transform.children().stream().anyMatch(ClassSources::sums);
    }

    private boolean sums(TypedSpec transform, String srcVar, StoreResolver.Context in) {
        return transform instanceof TypedNativeCall c && com.legend.builtin.Pure.AT_MATH_SUM.contains(c.callee().id())
                && ofRowsThatMayBeNone(c, srcVar, in) || transform.children().stream().anyMatch(k -> sums(k, srcVar, in));
    }

    /** Whether {@code c} is asked of values of the object {@code srcVar} that may be none, each a row of its own. */
    boolean ofRowsThatMayBeNone(TypedNativeCall c, String srcVar, StoreResolver.Context in) {
        return !c.args().isEmpty() && c.args().get(0).info().multiplicity() instanceof Multiplicity.Bounded b
                && b.lower() == 0 && readsVariable(c.args().get(0), srcVar)
                && !(b.isMany() && ofADocument(c.args().get(0), in));
    }

    /** Whether what {@code read} reads of an object is in the JSON record that gives the object: its lists, those read
     *  through objects too, are values in hand, where a table's have a row each. */
    boolean ofADocument(TypedSpec read, StoreResolver.Context in) {
        return switch (read) {
            case TypedVariable v -> Type.asClassType(v.info().type()) instanceof Type.ClassType of && givenAsJson(of.fqn(), in);
            case TypedPropertyAccess pa -> ofADocument(pa.source(), in)
                    && !(Type.asClassType(pa.source().info().type()) instanceof Type.ClassType of
                            && ctx.findAssociationOf(of.fqn(), pa.property()).isPresent());
            case TypedSpec n -> !n.children().isEmpty() && ofADocument(n.children().get(0), in);
        };
    }

    /** What {@code query} reads of the objects inside a JSON record that tables, with a row for each object, answer
     *  otherwise than the record's values, a list in hand; null where it reads none so. */
    @com.legend.base.Nullable String answeredOtherwise(TypedSpec query, StoreResolver.Context in) {
        java.util.stream.Stream<String> here = switch (query) {
            case com.legend.compiler.spec.typed.TypedProject p -> p.columns().stream().map(c -> inAColumn(valueOf(c.fn()),
                    in, false));
            case com.legend.compiler.spec.typed.TypedGroupBy g -> java.util.stream.Stream.concat(
                    g.keys().stream().flatMap(k -> k.fn().stream()), g.aggs().stream().map(a -> a.map()))
                    .map(f -> inAColumn(valueOf(f), in, true));
            case TypedNativeCall c when com.legend.builtin.Comparisons.EQUAL.contains(c.callee().id())
                    && c.args().stream().anyMatch(SourceQueries::toOne) -> c.args().stream().map(a -> inARecord(a, in))
                    .map(r -> r == null || !r.ofAList() ? null : "'" + r.path() + "', values of the objects of a list"
                            + " inside a JSON record, compared with one value");
            default -> java.util.stream.Stream.empty();
        };
        return java.util.stream.Stream.concat(here, query.children().stream().map(k -> answeredOtherwise(k, in)))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static TypedSpec valueOf(TypedLambda f) {
        return f.body().get(f.body().size() - 1);
    }

    private @com.legend.base.Nullable String inAColumn(TypedSpec value, StoreResolver.Context in, boolean grouped) {
        if (SourceQueries.toOne(value) || value instanceof TypedLambda) {
            return null;
        }
        if (!(value instanceof TypedPropertyAccess)) {
            return value.children().stream().map(k -> inAColumn(k, in, grouped)).filter(Objects::nonNull).findFirst()
                    .orElse(null);
        }
        InARecord r = inARecord(value, in);
        return r == null ? null : grouped ? "a group or an aggregate of '" + r.path() + "', a list inside a JSON record"
                : r.ofAList() && r.mayBeNone() ? "a column with a row for each object of a list inside a JSON record, where one"
                        + " may have no '" + r.path() + "'," : null;
    }

    /** Values read through the objects inside a JSON record: whether a list of these gives them, and whether one of
     *  the list may give none. */
    private record InARecord(String path, boolean ofAList, boolean mayBeNone) {}

    private @com.legend.base.Nullable InARecord inARecord(TypedSpec values, StoreResolver.Context in) {
        java.util.ArrayDeque<TypedPropertyAccess> path = new java.util.ArrayDeque<>();
        TypedSpec base = values;
        while (base instanceof TypedPropertyAccess step) {
            path.addFirst(step);
            base = step.source();
        }
        if (path.size() < 2 || SourceQueries.toOne(values) || !(base instanceof TypedVariable) || !ofADocument(values, in)) {
            return null;
        }
        boolean ofAList = false;
        boolean mayBeNone = false;
        for (TypedPropertyAccess step : path) {
            Multiplicity.Bounded own = ownMultiplicity(step);
            mayBeNone |= ofAList && own != null && !(own.isToOne() && own.lower() > 0);
            ofAList |= step != values && own != null && own.isMany();
        }
        return new InARecord(path.stream().map(TypedPropertyAccess::property).collect(java.util.stream.Collectors.joining(
                ".")), ofAList, mayBeNone);
    }

    private Multiplicity.@com.legend.base.Nullable Bounded ownMultiplicity(TypedPropertyAccess read) {
        return Type.asClassType(read.source().info().type()) instanceof Type.ClassType of
                && propertyOf(of.fqn(), read.property()).map(p -> p.multiplicity()).orElse(null)
                        instanceof Multiplicity.Bounded own ? own : null;
    }

    /** {@code read}, a property in a chain from many objects, of the one {@code object}. */
    TypedPropertyAccess ofOne(TypedSpec object, TypedPropertyAccess read) {
        ExprType own = Type.asClassType(object.info().type()) instanceof Type.ClassType of
                ? propertyOf(of.fqn(), read.property()).map(p -> new ExprType(read.info().type(), p.multiplicity()))
                        .orElse(read.info()) : read.info();
        return new TypedPropertyAccess(object, read.property(), SourceQueries.through(object, own));
    }

    /** Whether a JSON connection gives the objects of {@code classFqn}, or those its Pure set maps from. */
    private boolean givenAsJson(String classFqn, StoreResolver.Context in) {
        if (jsonConnection(classFqn, in) != null) {
            return true;
        }
        PureSet set;
        try {
            set = pureSet(dispatch(in, classFqn), classFqn, null, in);
        } catch (MappingResolutionException unmapped) {
            return false;   // whatever reads the class says so
        }
        StoreResolver.Context from = set == null ? null : contextOf(set, in);
        return set != null && (from == null || givenAsJson(set.from().fqn(), from));
    }

    private static boolean readsVariable(TypedSpec n, String name) {
        return n instanceof TypedVariable v && v.name().equals(name)
                || n.children().stream().anyMatch(k -> readsVariable(k, name));
    }

    /** The stored property of its source that {@code transform} reads though the source's own set leaves it out;
     *  null where it reads none. */
    @com.legend.base.Nullable String leftOut(PureSet set, TypedSpec transform, StoreResolver.Context context) {
        if (transform instanceof TypedPropertyAccess pa && pa.source() instanceof TypedVariable v
                && v.name().equals(set.srcVar()) && leavesOut(set.from().fqn(), pa.property(), context)) {
            return pa.property();
        }
        for (TypedSpec k : transform.children()) {
            String out = leftOut(set, k, context);
            if (out != null) {
                return out;
            }
        }
        return null;
    }

    /** A set mapped in Pure, as the function that realizes it. */
    record PureSet(String mappingFqn, String classFqn, @com.legend.base.Nullable String setId, TypedSpec extent,
            String srcVar, TypedNewInstance ctor, Type.ClassType from, List<String> versions) {}

    @com.legend.base.Nullable PureSet pureSet(String mappingFqn, String classFqn,
            @com.legend.base.Nullable String setId, StoreResolver.Context context) {
        MappingDefinition mapping = ctx.findMapping(mappingFqn).orElse(null);
        if (mapping == null) {
            return null;
        }
        MappingDefinition.ClassBinding set = findSet(mapping, classFqn, setId);
        if (set == null || !mapsFromAClass(set)) {
            return null;
        }
        composedClasses.add(classFqn);
        CompiledFunction cf = broughtIn(realizing(set));
        TypedMap map = (TypedMap) cf.body().get(cf.body().size() - 1);
        TypedNewInstance ctor = (TypedNewInstance) map.mapper().body().get(map.mapper().body().size() - 1);
        TypedSpec extent = map.source();
        if (outside.transforms()) {
            extent = outsideStore(extent);
            ctor = (TypedNewInstance) outsideStore(ctor);
        }
        extent = callsInlined(extent);
        Map<String, TypedSpec> transforms = new LinkedHashMap<>();
        List<String> mappedAgain = set instanceof MappingDefinition.ClassBinding.Pure pure ? pure.mappedAgain()
                : List.of();
        ctor.properties().forEach((k, v) -> transforms.put(k, mappedAgain.contains(k)
                ? new com.legend.compiler.spec.typed.TypedRefusal(k, classFqn, new NotImplementedException(
                        com.legend.error.CatalogFeature.M2M_TRANSFORM,
                        "its model-to-model set in '" + mappingFqn + "' maps it by more than one line, whose values"
                                + " together are the property's"), v.info())
                : callsInlined(v)));
        ctor = new TypedNewInstance(ctor.classFqn(), transforms, ctor.info(), ctor.evaluation());
        return new PureSet(mappingFqn, classFqn, setIdOf(set), extent, map.mapper().parameters().get(0), ctor,
                (Type.ClassType) Objects.requireNonNull(Type.asClassType(map.source().info().type())),
                set instanceof MappingDefinition.ClassBinding.Pure pure ? pure.versions() : List.of());
    }

    /** The source a JSON connection gives the class a set maps from. */
    ClassSource jsonSource(PureSet set, StoreResolver.Context context) {
        String from = set.from().fqn();
        return JsonSourceFrame.frame(ctx, set.mappingFqn(), from, Objects.requireNonNull(jsonConnection(from, context)),
                context);
    }

    /** A constraint's function over {@code $this}, its calls inlined. */
    Derived constraintBody(String fqn) {
        CompiledFunction cf = compileConstraintFn(fqn);
        return new Derived(cf.signature().parameters().get(0).name(), List.of(),
                callsInlined(cf.body().get(cf.body().size() - 1)));
    }

    /** A constraint's function and its message's, as compiled. */
    List<CompiledFunction> constraintFunctions(com.legend.compiler.element.TypedConstraint constraint) {
        List<CompiledFunction> out = new ArrayList<>();
        out.add(compileConstraintFn(constraint.predicateFqn()));
        constraint.messageFqn().ifPresent(m -> out.add(compileConstraintFn(m)));
        return out;
    }

    /** A qualified property's body, its calls inlined. */
    record Derived(String thisVar, List<String> params, TypedSpec body) {}

    @com.legend.base.Nullable Derived derived(String classFqn, String property, int args) {
        if (!(ctx.findProperty(classFqn, property).orElse(null)
                instanceof com.legend.compiler.element.Property.Derived d) || d.parameters().size() != args) {
            return null;
        }
        CompiledFunction cf = compileSynthFn(d.bodyFunctionFqn());
        // each let's value stands where the statements after it read it
        Map<String, TypedSpec> lets = new LinkedHashMap<>();
        for (TypedSpec statement : cf.body().subList(0, cf.body().size() - 1)) {
            if (!(statement instanceof com.legend.compiler.spec.typed.TypedLet let)) {
                throw new NotImplementedException(CatalogFeature.M2M_TRANSFORM, "derived graph leaf '" + property
                        + "' of '" + classFqn + "' has a statement before its last that is no let, which is not"
                        + " supported yet");
            }
            lets.put(let.name(), com.legend.compiler.spec.typed.TypedSubst.apply(let.value(), lets));
        }
        TypedSpec last = cf.body().get(cf.body().size() - 1);
        TypedSpec value = com.legend.compiler.spec.typed.TypedSubst.apply(
                last instanceof com.legend.compiler.spec.typed.TypedLet let ? let.value() : last, lets);
        var ps = cf.signature().parameters();
        return new Derived(ps.get(0).name(), ps.subList(1, ps.size()).stream().map(q -> q.name()).toList(),
                callsInlined(value));
    }

    /** The key a node is written under. */
    String graphKey(String classFqn, com.legend.compiler.spec.typed.TypedGraphTree t) {
        // a qualified property's value is written under its call; its objects under its name
        boolean call = ctx.findProperty(classFqn, t.property()).orElse(null)
                instanceof com.legend.compiler.element.Property.Derived d
                && !(Type.asClassType(d.type()) instanceof Type.ClassType);
        return call || !t.args().isEmpty() ? GraphEmission.callKey(t) : t.property();
    }

    /** The tree of a class-typed node written with none. */
    List<com.legend.compiler.spec.typed.TypedGraphTree> scalarTree(PureSet set) {
        List<com.legend.compiler.spec.typed.TypedGraphTree> out = new ArrayList<>();
        set.ctor().properties().forEach((k, v) -> {
            if (!(Type.asClassType(v.info().type()) instanceof Type.ClassType)
                    && ctx.findProperty(set.classFqn(), k).isPresent()) {
                out.add(new com.legend.compiler.spec.typed.TypedGraphTree(k, List.of()));
            }
        });
        return out;
    }

    TypedSpec callsInlined(TypedSpec n) {
        return n instanceof TypedUserCall uc && uc.callee().body().isPresent()
                ? inlined(n) : n.mapChildren(this::callsInlined);
    }

    /** {@code n}, an association's condition between sets one of which is mapped in Pure, its calls inlined: the code
     *  of a function it calls is placed as a qualified property's is ({@link #compileSynthFn}). */
    TypedSpec conditionInlined(TypedSpec n) {
        if (n instanceof TypedUserCall uc && uc.callee().body().isPresent()) {
            return outside.transforms() && !composedClasses.isEmpty() ? outsideStore(n) : inlined(n);
        }
        return n.mapChildren(this::conditionInlined);
    }

    /** The context a set's source class is read in; null where a JSON connection gives it. */
    StoreResolver.@com.legend.base.Nullable Context contextOf(PureSet set, StoreResolver.Context context) {
        if (jsonConnection(set.from().fqn(), context) != null) {
            return null;
        }
        boolean itself = set.from().fqn().equals(set.classFqn());
        if (context.explicitMapping() == null && !itself && chainOf(context).isEmpty()) {
            return context;   // the runtime's own dispatch finds each class's mapping
        }
        String in = sourceMapping(set.from().fqn(), set.mappingFqn(), itself, context);
        return new StoreResolver.Context(in, context.runtimeFqn(), context.chainMappings(), context.jsonSources(),
                context.constructedScope(), context.executedExtent(), context.extentFrame());
    }

    /** Whether {@code set} is a model-to-model one, which maps from a class. */
    private boolean mapsFromAClass(MappingDefinition.@com.legend.base.Nullable ClassBinding set) {
        if (!(set instanceof MappingDefinition.ClassBinding.Pure)) {
            return false;
        }
        List<TypedSpec> body = specs.compile(realizing(set)).body();
        return body.get(body.size() - 1) instanceof TypedMap map
                && Type.relationSchema(map.source().info().type()) == null
                && Type.asClassType(map.source().info().type()) instanceof Type.ClassType;
    }

    /** The one function that realizes {@code set}. */
    private TypedFunction realizing(MappingDefinition.ClassBinding set) {
        List<TypedFunction> fns = ctx.findFunction(set.functionFqn());
        if (fns.size() != 1) {
            throw new IllegalStateException("resolver bug: realizing function '" + set.functionFqn() + "' for class '"
                    + set.classFqn() + "' has " + fns.size() + " overloads; synthesized FQNs are unique");
        }
        return fns.get(0);
    }

    /** The mapping in which a set of {@code mappingFqn} reads {@code from}, the class it maps from. Under a chain of
     *  mappings that is the chain's next one after the set's, as legend-engine reads each in the next. Where there is
     *  none, or it does not bind the class, it is the set's own, which a set of the class {@code itself} never reads
     *  itself in, and else the one the context names for the class. A declared runtime's chain names no other. */
    private String sourceMapping(String from, String mappingFqn, boolean itself, StoreResolver.Context context) {
        if (context.isNone()) {
            return mappingFqn;
        }
        List<String> chain = chainOf(context);
        int next = chain.indexOf(mappingFqn) + 1;
        if (next < chain.size() && binds(chain.get(next), from)) {
            return chain.get(next);
        }
        if (!itself && binds(mappingFqn, from)) {
            return mappingFqn;
        }
        if (next < chain.size() && context.chainMappings() == null) {
            throw new MappingResolutionException("class '" + from + "', which a set of mapping '" + mappingFqn
                    + "' maps from, is not mapped in '" + chain.get(next) + "', the next mapping of the chain runtime '"
                    + context.runtimeFqn() + "' binds", from);
        }
        return dispatch(context, from, itself ? mappingFqn : null);
    }

    /** The url of the JSON connection {@code context} gives {@code classFqn}: its runtime value's, or the declared
     *  runtime's where it is no value; null where it gives none. */
    private @com.legend.base.Nullable String jsonConnection(String classFqn, StoreResolver.Context context) {
        if (context.jsonSources() != null) {
            return context.jsonSources().get(classFqn);
        }
        return ctx.jsonConnections(context.runtimeFqn()).stream().filter(j -> j.className().equals(classFqn))
                .findFirst().map(com.legend.model.JsonModelConnection::url).orElse(null);
    }

    /** The mappings {@code context}'s model store is a chain of: those the query or its runtime value carries, or
     *  those the declared runtime binds where neither says. */
    private List<String> chainOf(StoreResolver.Context context) {
        if (context.chainMappings() != null) {
            return context.chainMappings();
        }
        List<List<String>> chains = ctx.modelChains(context.runtimeFqn());
        if (chains.size() > 1) {
            throw new MappingResolutionException("runtime '" + context.runtimeFqn() + "' binds " + chains.size()
                    + " ModelChainConnections, and a runtime has one: merge their mappings into one",
                    context.runtimeFqn());
        }
        return chains.isEmpty() ? List.of() : chains.get(0);
    }

    /** {@code value}: the source an M2M set maps from here, null for the one it names. */
    private ClassSource build(MappingDefinition mapping, String classFqn,
            MappingDefinition.@com.legend.base.Nullable ClassBinding binding,
            StoreResolver.Context context, @com.legend.base.Nullable ClassSource value) {
        String mappingFqn = mapping.qualifiedName();
        if (binding == null) {
            // MIXED-KIND UNION (route b, XSTORE_LEG design note): a union
            // with a Pure (M2M) member has no eager synthesis — the member
            // list rides the normalized model and the arms build HERE, per
            // member, over composed ClassSources (a member's own miss is refused in findSet).
            List<String> mixed = ctx.mixedUnionMembers(mappingFqn, classFqn);
            if (mixed != null) {
                return mixedUnionSource(mappingFqn, classFqn, mixed, context);
            }
            // JSON SOURCE FRAME (XStore §1): an unmapped class carried by a
            // JsonModelConnection in the execution context realizes as its
            // payload's data: source relation — the class declaration is the
            // schema.
            String jsonUrl = jsonConnection(classFqn, context);
            if (jsonUrl != null && withheld(List.of(mappingFqn), classFqn).isEmpty()) {
                return JsonSourceFrame.frame(ctx, mappingFqn, classFqn,
                        jsonUrl, context);
            }
            @com.legend.base.Nullable Withheld withheld = ctx.mappingPoison(mappingFqn, classFqn).orElse(null);
            throw Withheld.refusing(new MappingResolutionException("class '" + classFqn
                    + "' is not mapped in mapping '" + mappingFqn + "'"
                    + (withheld == null ? "" : " (" + withheld.reason() + ")"), classFqn), withheld);
        }

        // an OPERATION with several arms: the binding's FACT names them (the
        // set ids its body concatenates) — the stack builder composes the
        // source from the arms (design §11); nothing reads the body. An
        // inheritance operation with one mapped member is that member's own
        // synthesis and takes the plain path below.
        if (binding instanceof MappingDefinition.ClassBinding.Operation op
                && op.memberSetIds().size() > 1) {
            return stacks.build(mappingFqn, classFqn, mapping, op, context);
        }

        CompiledFunction cf = rowsAsTheirTables(broughtIn(realizing(binding)));

        // The terminal contract: a single-statement body whose last statement
        // is map(pipeline, row | ^Class(...)). Anything else is a normalizer
        // contract violation — the H1 census guarantees these bodies compile,
        // and the normalizer emits exactly this shape.
        TypedSpec last = cf.body().get(cf.body().size() - 1);
        if (!(last instanceof TypedMap map)) {
            throw new IllegalStateException("resolver bug: mapping body terminal for '"
                    + classFqn + "' in '" + mappingFqn + "' is "
                    + last.getClass().getSimpleName() + ", expected TypedMap"
                    + " (normalizer contract: pipeline -> map(row|^Class(...)))");
        }
        TypedLambda mapper = map.mapper();
        TypedSpec mapperBody = mapper.body().get(mapper.body().size() - 1);
        if (!(mapperBody instanceof TypedNewInstance ctor)
                || mapper.parameters().size() != 1) {
            throw new IllegalStateException("resolver bug: map terminal for '"
                    + classFqn + "' in '" + mappingFqn + "' is not a 1-param"
                    + " ^Class(...) constructor lambda: "
                    + mapperBody.getClass().getSimpleName());
        }

        TypedSpec pipeline = sealExtentWindows(map.source());
        Type.RelationType rowType = Type.relationSchema(pipeline.info().type());
        if (rowType == null) {
            // a set mapped in Pure has no rows of its own: a query over its class is its source's query
            if (Type.asClassType(pipeline.info().type()) instanceof Type.ClassType) {
                throw new NotImplementedException(com.legend.error.CatalogFeature.M2M_TRANSFORM, "class '" + classFqn
                        + "' is mapped in Pure in '" + mappingFqn + "', and is read here as rows of its own, which is"
                        + " not supported yet");
            }
            throw new IllegalStateException("resolver bug: mapping pipeline for '"
                    + classFqn + "' in '" + mappingFqn + "' types as "
                    + pipeline.info().type().typeName() + ", expected a relation row");
        }

        pipeline = onSubstitutedStores(pipeline, mapping.resolvedStores());

        // Binding-table conformance: every ^Class key is a declared property.
        // (Full type/multiplicity conformance is G's guarantee — the body
        // compiled through NewChecker's strict subsumption. This assert
        // catches property-set drift loudly at the extraction seam.)
        Map<String, TypedSpec> bindings = new LinkedHashMap<>();
        for (Map.Entry<String, TypedSpec> e : ctor.properties().entrySet()) {
            // NewChecker is the construction gate: a ctor key that is not a
            // class property can ONLY be a validated mapping-LOCAL property
            // (+id: Integer[1]: COL — owned by the mapping); it binds like
            // any other (XStore predicates read locals through bindings)
            bindings.put(e.getKey(), e.getValue());
        }

        // the engine's resolvePrimaryKey order (RelationalRootForm.primaryKeyColumns, 2026-10-17: the Cypher
        // island's identity, docs/CYPHER_TCK_TO_ZERO_PLAN_2026_10_17.md W2): the mapping's declared ~primaryKey
        // columns first; the root table's PRIMARY KEY flags only when the mapping declares none; never any other
        // column (a class with neither has no identity, which elementId refuses by name)
        List<String> identity = binding.primaryKeyColumns().isEmpty()
                ? RelationalRootForm.primaryKeyColumns(classFqn, pipeline, mappingFqn, ctx)
                : binding.primaryKeyColumns();
        pseudoBindings(bindings, rowType, mapper.parameters().get(0), identity);

        ForeignKeyIdentity.register(bindings, ctor, mapper.parameters().get(0),
                pipeline, rowType, mapping, ctx);

        // SAME-SOURCE SUBTYPE DISPATCH for nav targets (#71, extends
        // family): a subclass mapped over the SAME root table (F[f]
        // extends [e]) contributes stc_<F>___<prop> pseudo-bindings from
        // its OWN ctor fields renamed onto this row — subType(@F).prop
        // casts through associations read them as ordinary leaves (engine
        // golden testExtendsForPropertyMapping.pure result4: the cast is
        // a plain same-row column read). Different-source, slot-reading,
        // or ctor-valued sub bindings stay un-synthesized (loud
        // downstream). Local bindings only — extends is same-mapping.
        Map<String, com.legend.compiler.spec.typed.TypedNavigate>
                stcNavTransplants = new LinkedHashMap<>();
        for (MappingDefinition.ClassBinding cb
                : mapping.bindings().ofClasses(ctx.subtree(classFqn))) {
            ClassSource sub;
            try {
                sub = get(mappingFqn, cb.classFqn(), context);
            } catch (RuntimeException notBuildable) {
                // a broken subclass mapping must not poison the PARENT
                // source — casts to it stay loud at their own read
                continue;
            }
            if (!sameRootTable(sub.pipeline(), pipeline)
                    && !sameRootTableUnderSubstitution(mapping,
                            sub.pipeline(), pipeline)) {
                continue;
            }
            if (!cb.classFqn().equals(classFqn)) {
                castOnParentRows.add(cb.classFqn());
            }
            java.util.Set<String> subSlots =
                    Pipelines.slotAliases(sub.pipeline());
            String pfx = com.legend.model.ClassMapping
                    .subTypeColumnPrefix(cb.classFqn());
            ExprType rowInfo = ExprType.one(rowType);
            var subNavSteps = Pipelines.navSteps(sub.pipeline());
            for (Map.Entry<String, TypedSpec> be : sub.bindings().entrySet()) {
                if (com.legend.model.ClassMapping.isSubTypeColumn(be.getKey())) {
                    continue;
                }
                // ctor-valued (EMBEDDED) sub bindings transplant like any
                // other same-row read when they touch no slot alias — the
                // generic rename below re-roots the ctor's column reads
                // and Substitution's ctor drill serves the cast leaves
                // (#71 single-table hierarchies); slot-reading ctors stay
                // un-synthesized (loud downstream)
                // a CLASS-typed slot read (rating:@Product_Rating on the
                // subclass): the cast hop navigates the SUB's slot — the
                // step TRANSPLANTS into this pipeline under the stc alias
                // (same root table, so its condition reads this row), and
                // the pseudo-binding is an ordinary slot read the demand /
                // SubNav machinery walks. Sibling-reading conditions stay
                // un-synthesized (their aliases don't exist here — loud).
                TypedSpec inner = Pipelines.unwrapToOne(be.getValue());
                if (inner instanceof TypedPropertyAccess spa
                        && spa.source() instanceof TypedVariable spv
                        && spv.name().equals(sub.rowVar())
                        && subNavSteps.containsKey(spa.property())
                        && Type.asClassType(inner.info().type()) instanceof Type.ClassType) {
                    var st = subNavSteps.get(spa.property());
                    java.util.Set<String> siblings =
                            new java.util.LinkedHashSet<>(subSlots);
                    siblings.remove(spa.property());
                    boolean readsSibling = false;
                    for (TypedSpec pb : st.predicate().body()) {
                        for (String sp0 : st.predicate().parameters()) {
                            if (Pipelines.referencesAliasOn(pb, sp0, siblings)) {
                                readsSibling = true;
                            }
                        }
                    }
                    if (!readsSibling) {
                        String stcAlias = pfx + be.getKey();
                        stcNavTransplants.putIfAbsent(stcAlias, st);
                        bindings.putIfAbsent(stcAlias, new TypedPropertyAccess(
                                new TypedVariable(mapper.parameters().get(0),
                                        rowInfo),
                                stcAlias, inner.info()));
                    }
                    continue;
                }
                if (Pipelines.referencesAliasOn(be.getValue(),
                        sub.rowVar(), subSlots)) {
                    continue;
                }
                bindings.putIfAbsent(pfx + be.getKey(),
                        Pipelines.rewriteRowReads(be.getValue(), sub.rowVar(),
                                Map.of(), java.util.Set.of(),
                                v -> new TypedVariable(
                                        mapper.parameters().get(0), rowInfo)));
            }
        }
        for (var tr : stcNavTransplants.entrySet()) {
            var st = tr.getValue();
            pipeline = new com.legend.compiler.spec.typed.TypedNavigate(
                    pipeline, java.util.Optional.of(tr.getKey()), st.target(),
                    st.predicate(), st.form(), pipeline.info());
        }

        // A ~func Relation pipeline may ITSELF be a class query
        // (PersonWithFirmId.all()->filter->project — the relation-family
        // MixedMapping): resolve it recursively with a FRESH resolver
        // instance (own per-resolution state — never the caller's frame)
        // against this same mapping. Self-referential ~funcs would recurse
        // across instances — no corpus shape does; a cycle dies by stack,
        // loudly, not silently.
        if (anchoredInFlow(pipeline)) {
            var nested = new StoreResolver(ctx, specs, outside, served)
                    .resolve(java.util.List.of(pipeline), null, mappingFqn);
            pipeline = nested.get(0);
        }

        return new ClassSource(mappingFqn, classFqn, setIdOf(binding),
                pipeline, mapper.parameters().get(0), bindings, rowType, false, context);
    }

    /** {@code n}, a set's own rows, each table read on the connection of the store the mapping substitutes for its
     *  own ({@code include m[A->B]}): the table is still the one the included mapping names. */
    private static TypedSpec onSubstitutedStores(TypedSpec n, Map<String, String> substitutes) {
        if (substitutes.isEmpty()) {
            return n;
        }
        if (n instanceof com.legend.compiler.spec.typed.TypedTableReference t) {
            return t.onConnectionOf(substitutes.getOrDefault(t.store(), t.store()));
        }
        return n.mapChildren(c -> onSubstitutedStores(c, substitutes));
    }

    private static boolean anchoredInFlow(TypedSpec n) {
        return Anchors.anchoredInFlow(n);
    }

    /**
     * Whether {@code mappingFqn} (or its includes) binds {@code classFqn} —
     * the runtime-dispatch probe: a multi-mapping runtime picks the ONE
     * candidate that binds the fetched class. Never throws (a multi-set-ID
     * binding still counts as "binds"; the loud path is {@link #get}).
     */
    public boolean binds(String mappingFqn, String classFqn) {
        return ctx.findMapping(mappingFqn)
                .map(m -> bindsIn(m, classFqn, new LinkedHashSet<>()))
                .orElse(false);
    }

    private boolean bindsIn(MappingDefinition mapping, String classFqn,
                            LinkedHashSet<String> visited) {
        if (!visited.add(mapping.qualifiedName())) {
            return false;
        }
        if (!mapping.bindings().ofClass(classFqn).isEmpty()
                || ctx.mixedUnionMembers(mapping.qualifiedName(), classFqn) != null) {
            return true;
        }
        for (MappingInclude inc : mapping.includes()) {
            MappingDefinition inner = ctx.findMapping(inc.mappingPath()).orElseThrow(() ->
                    new MappingResolutionException("mapping '" + mapping.qualifiedName()
                            + "' includes unknown mapping '" + inc.mappingPath()
                            + "' (a silently-unresolved include hid class bindings)"));
            if (bindsIn(inner, classFqn, visited)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The class binding within {@code mapping} or its includes: hits are
     * collected across the WHOLE include closure — a class bound by two
     * included mappings is a loud ambiguity (real Legend errors on
     * duplicate class mappings), never a silent depth-first pick. A local
     * binding shadows included ones (checked first, include semantics).
     * Multi-set-ID within one mapping is a legal-but-unbuilt feature (H5).
     */
    /** As {@link #sameRootTable}, but stores equated through the mapping's
     * include-closure STORE SUBSTITUTIONS ({@code include m[db->MyDb]}):
     * the included set's pipeline keeps the ORIGINAL store name while a
     * local subclass extends it against the substituted one — same
     * physical table, two spellings of the store. */
    private boolean sameRootTableUnderSubstitution(MappingDefinition mapping,
            TypedSpec a, TypedSpec b) {
        var ra = rootTableOf(a);
        var rb = rootTableOf(b);
        if (ra == null || rb == null || !ra.table().equals(rb.table())) {
            return false;
        }
        java.util.LinkedHashSet<String> visited = new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<MappingDefinition> work = new java.util.ArrayDeque<>();
        work.add(mapping);
        while (!work.isEmpty()) {
            MappingDefinition m = work.poll();
            if (!visited.add(m.qualifiedName())) {
                continue;
            }
            for (MappingInclude inc : m.includes()) {
                for (MappingInclude.StoreSubstitution sub
                        : inc.substitutions()) {
                    if ((sub.originalStore().equals(ra.store())
                                && sub.replacementStore().equals(rb.store()))
                            || (sub.originalStore().equals(rb.store())
                                && sub.replacementStore().equals(ra.store()))) {
                        return true;
                    }
                }
                ctx.findMapping(inc.mappingPath()).ifPresent(work::add);
            }
        }
        return false;
    }

    /** Whether a source built so far reads {@code subclass}'s properties on a superclass's own rows: a cast there reads
     *  them on every row, the subclass's or not. */
    boolean castsOnParentRows(String subclass) {
        return castOnParentRows.contains(subclass);
    }

    /** Both pipelines scan the SAME leftmost physical table. */
    private static boolean sameRootTable(TypedSpec a, TypedSpec b) {
        com.legend.compiler.spec.typed.TypedTableReference ra = rootTableOf(a);
        com.legend.compiler.spec.typed.TypedTableReference rb = rootTableOf(b);
        return ra != null && rb != null
                && ra.store().equals(rb.store())
                && ra.table().equals(rb.table());
    }

    /** The class source with its ROOT table identity standing for a planned
     * frame's CTE (rung 12): the first table reference of the pipeline, the
     * rest of the pipeline untouched. */
    /** A PLAIN pipeline (rung 12): mapping filters over ONE table — no join
     * step, no union, no view root, no groupBy — the shape a planned frame's
     * root rows can stand in for whole. */
    static boolean plainPipeline(TypedSpec pipeline) {
        return plainRoot(pipeline) != null;
    }

    private static com.legend.compiler.spec.typed.@com.legend.base.Nullable TypedTableReference
            plainRoot(TypedSpec pipeline) {
        TypedSpec p = pipeline;
        while (p instanceof TypedFilter f) {
            p = f.source();
        }
        return p instanceof com.legend.compiler.spec.typed.TypedTableReference tr ? tr : null;
    }

    /** The same class source whose pipeline IS a planned frame's CTE (rung 12):
     * the frame's rows already passed the mapping filters, so the pipeline is
     * the table reference alone, redirected to the frame — the bindings read
     * the same columns. Loud when the pipeline is not plain: the executor
     * plans a class frame only for {@link #plainPipeline} sources. */
    static ClassSource withRootFrame(ClassSource cs, String frame) {
        var tr = plainRoot(cs.pipeline());
        if (tr == null) {
            throw new IllegalStateException("rung 12: planned class frame '" + frame
                    + "' over a non-plain pipeline of " + cs.classFqn() + " in " + cs.mappingFqn());
        }
        return new ClassSource(cs.mappingFqn(), cs.classFqn(), cs.setId(), tr.withFrame(frame),
                cs.rowVar(), cs.bindings(), cs.rowType(),
                cs.composedPrefix(), cs.castGate(), cs.merged(), cs.context());
    }

    static com.legend.compiler.spec.typed.@com.legend.base.Nullable TypedTableReference
            rootTableOf(TypedSpec n) {
        if (n instanceof com.legend.compiler.spec.typed.TypedTableReference tr) {
            return tr;
        }
        for (TypedSpec c : n.children()) {
            var r = rootTableOf(c);
            if (r != null) {
                return r;
            }
        }
        return null;
    }

    private MappingDefinition.@com.legend.base.Nullable ClassBinding findBinding(MappingDefinition mapping,
                                                       String classFqn,
                                                       LinkedHashSet<String> visited) {
        return findBinding(mapping, classFqn, null, visited);
    }

    /** {@code setId} non-null = H5 SET-ID DISPATCH: a route naming a set
     * resolves to THAT set's binding, root-ness irrelevant. Null = the
     * class-level lookup: the ROOT binding wins among a class's set
     * bindings (engine .all() = root only); a rootless multi-set class
     * yields no class-level binding (the normalizer's implicit-union
     * poison explains the 0-binder error). */
    MappingDefinition.@com.legend.base.Nullable ClassBinding findBinding(MappingDefinition mapping,
                                                       String classFqn,
                                                       @com.legend.base.Nullable String setId,
                                                       LinkedHashSet<String> visited) {
        List<MappingDefinition.ClassBinding> local = new ArrayList<>();
        for (MappingDefinition.ClassBinding cb : mapping.bindings().ofClass(classFqn)) {
            if (setId == null || setId.equals(com.legend.model.SetId.of(cb))) {
                local.add(cb);
            }
        }
        if (setId == null && local.size() > 1) {
            // an AggregationAware main's VIEWS are sets the ROUTER picks by
            // id (AggregationAwareRouting) — never class-level candidates
            // (engine: .all() is the main set; a view is a rewrite target)
            java.util.Set<String> viewIds = new java.util.HashSet<>();
            for (MappingDefinition.ClassBinding cb : local) {
                if (cb instanceof MappingDefinition.ClassBinding.Relational rb) {
                    for (var v : rb.aggregateViews()) {
                        viewIds.add(v.setId());
                    }
                }
            }
            if (!viewIds.isEmpty()) {
                local = local.stream()
                        .filter(cb -> cb.setId() == null || !viewIds.contains(cb.setId()))
                        .toList();
            }
        }
        if (setId == null && local.size() > 1) {
            List<MappingDefinition.ClassBinding> roots = local.stream()
                    .filter(MappingDefinition.ClassBinding::root).toList();
            if (roots.size() == 1) {
                local = roots;
            } else if (roots.isEmpty()) {
                local = List.of();   // rootless multi-set: 0-binder + poison
            } else {
                throw new MappingResolutionException("class '" + classFqn
                        + "' has " + roots.size() + " ROOT set bindings in"
                        + " mapping '" + mapping.qualifiedName() + "'",
                        classFqn);
            }
        }
        if (local.size() == 1) {
            // the mapping's own binding beats every include's (the engine's
            // rootClassMappingByClass: includes' answers first, then own,
            // the LAST root wins — clean-sheet homework R1); duplicate set
            // ids across a closure are rejected at Phase E (R5), as the
            // engine's compiler rejects them
            return local.get(0);
        }
        visited.add(mapping.qualifiedName());
        // R1 among the includes: each include answers with its own rule
        // (own beats its includes'); the LATER include beats the earlier.
        // A class mapped in two included mappings is legal in the engine;
        // the old "ambiguously mapped" wall here was ours alone.
        MappingDefinition.ClassBinding last = null;
        for (MappingInclude inc : mapping.includes()) {
            if (visited.contains(inc.mappingPath())) {
                continue;
            }
            MappingDefinition inner = ctx.findMapping(inc.mappingPath()).orElseThrow(() ->
                    new MappingResolutionException("mapping '" + mapping.qualifiedName()
                            + "' includes unknown mapping '" + inc.mappingPath() + "'"));
            MappingDefinition.ClassBinding found = findBinding(inner, classFqn, setId, visited);
            if (found != null) {
                last = found;
            }
        }
        return last;
    }

    /** Per-class dispatch: the runtime candidate that BINDS the class wins. */
    String dispatch(StoreResolver.Context context, String classFqn) {
        return dispatch(context, classFqn, null);
    }

    /** {@code exclude} non-null names a mapping the dispatch must NOT
     * pick — a SELF-SOURCED M2M's upstream layer. */
    private String dispatch(StoreResolver.Context context, String classFqn,
            @com.legend.base.Nullable String exclude) {
        String explicitMapping = context.explicitMapping();
        String runtimeFqn = context.runtimeFqn();
        List<String> chainMappings = context.chainMappings() == null ? List.of() : context.chainMappings();
        if (explicitMapping != null) {
            // MAPPING CHAIN (XStore leg slice 1): a class the explicit
            // mapping does NOT bind resolves through the runtime value's
            // ModelChainConnection mappings — the M2M ~src route (engine:
            // the ModelStore's connection IS another mapping). Exactly-one
            // binder, loud otherwise; no chain = the explicit mapping's
            // own downstream wall stays.
            if (!chainMappings.isEmpty()
                    && (!binds(explicitMapping, classFqn)
                            || explicitMapping.equals(exclude))) {
                List<String> chainBinders = chainMappings.stream()
                        .distinct()
                        .filter(m -> !m.equals(exclude) && binds(m, classFqn))
                        .toList();
                if (chainBinders.size() == 1) {
                    return chainBinders.get(0);
                }
                throw new MappingResolutionException("class '" + classFqn
                        + "' is not mapped in '" + explicitMapping
                        + "' and its ModelChainConnection "
                        + chainMappings + " has "
                        + chainBinders.size() + " binders — chain dispatch"
                        + " needs exactly one", classFqn);
            }
            if (!explicitMapping.equals(exclude)) {
                return explicitMapping;
            }
            // the EXCLUDED explicit mapping (self-sourced M2M upstream)
            // with no chain: fall through to the runtime candidates
            if (runtimeFqn == null) {
                throw new MappingResolutionException("self-sourced class '"
                        + classFqn + "' needs an upstream layer, but the"
                        + " context names only mapping '" + explicitMapping
                        + "' (no runtime candidate set)", classFqn);
            }
        }
        // NO explicit mapping but a CHAIN channel (query-side
        // withChainedMappings->from(rt), or a ModelChainConnection-only
        // runtime): the chain mappings ARE the dispatch candidates —
        // engine semantics, same exactly-one rule as the explicit arm
        // (slice-1 job 1: this arm existed only behind an explicit
        // mapping, so runtime-only chains fell to the ambient
        // candidate list).
        if (explicitMapping == null && !chainMappings.isEmpty()) {
            List<String> chainBinders = chainMappings.stream()
                    .distinct()
                    .filter(m -> !m.equals(exclude) && binds(m, classFqn))
                    .toList();
            if (chainBinders.size() == 1) {
                return chainBinders.get(0);
            }
            throw new MappingResolutionException("class '" + classFqn
                    + "' chain dispatch over " + chainMappings + " has "
                    + chainBinders.size() + " binders — needs exactly one",
                    classFqn);
        }
        // NO explicit mapping, NO chain: dispatch by the DECLARED
        // runtime's mapping list — a model-declared Runtime naming its
        // mappings is real engine API (the unit fixtures' test::
        // TestRuntime). The HARNESS compensation is gone regardless:
        // the corpus overlay runtime (rcorpus::Rt) now declares an
        // EMPTY mapping list (slice-1 job 1 — every corpus consumer
        // threads the call site's own mapping), so a corpus query
        // landing here walls loudly on zero candidates.
        com.legend.model.RuntimeDefinition rt = ctx.findRuntime(runtimeFqn).orElseThrow(() ->
                new MappingResolutionException(runtimeFqn != null && ctx.findDeployment(runtimeFqn).isPresent()
                        ? "the class '" + classFqn + "' is read through a mapping, and the query names none: the"
                                + " deployment '" + runtimeFqn + "' holds tables, not a model"
                        : "unknown runtime '" + runtimeFqn + "'", runtimeFqn));
        List<String> binders = rt.mappings().stream()
                .distinct()   // a runtime listing a mapping twice is not ambiguity
                .filter(m -> !m.equals(exclude) && binds(m, classFqn))
                .toList();
        if (binders.size() != 1) {
            // A 2-binder error is ambiguity, not poisoning.
            java.util.Map<String, Withheld> withheld = binders.isEmpty() ? withheld(rt.mappings(), classFqn)
                    : java.util.Map.of();
            if (binders.isEmpty() && withheld.isEmpty() && !rt.mappings().isEmpty()
                    && jsonConnection(classFqn, context) != null) {
                return rt.mappings().get(0);   // the runtime gives the class itself, whichever mapping is asked
            }
            StringBuilder why = new StringBuilder();
            withheld.forEach((mapping, by) -> why.append("; '").append(mapping)
                    .append("' failed to normalize this class: ").append(by.reason()));
            throw Withheld.refusing(new MappingResolutionException("runtime '" + runtimeFqn
                    + "' has " + binders.size() + " mappings binding class '"
                    + classFqn + "' (of " + rt.mappings().size()
                    + " candidates); class-query dispatch needs exactly one" + why,
                    classFqn), withheld.values().stream().findFirst().orElse(null));
        }
        return binders.get(0);
    }

    /** Why {@code classFqn}'s set in {@code mappings}, or in a mapping they include, failed to build (a tolerant
     *  build's record), by mapping; empty where none did. */
    private java.util.Map<String, Withheld> withheld(List<String> mappings, String classFqn) {
        java.util.Map<String, Withheld> out = new LinkedHashMap<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>(mappings);
        while (!queue.isEmpty()) {
            String m = queue.poll();
            if (!seen.add(m)) {
                continue;
            }
            ctx.mappingPoison(m, classFqn).ifPresent(by -> out.put(m, by));
            ctx.findMapping(m).ifPresent(def -> def.includes().forEach(inc -> queue.add(inc.mappingPath())));
        }
        return out;
    }
}
