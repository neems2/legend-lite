package com.legend.compiler.spec;

import com.legend.builtin.Pure;
import com.legend.compiler.ModelBuilder;
import com.legend.compiler.ResolvedNames;
import com.legend.compiler.element.MilestoningStrategy;
import com.legend.compiler.element.Property;
import com.legend.compiler.element.Temporal;
import com.legend.compiler.element.TypedClass;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCLatestDate;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedGraphFetch;
import com.legend.compiler.spec.typed.TypedGraphTree;
import com.legend.compiler.spec.typed.TypedGraphTreeValue;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedMilestonedAccess;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.model.AssociationDefinition;
import com.legend.model.FunctionId;
import com.legend.model.SynthHat;
import com.legend.platform.CoreFn;
import com.legend.protocol.spec.AppliedFunction;
import com.legend.protocol.spec.CDate;
import com.legend.protocol.spec.CLatestDate;
import com.legend.protocol.spec.CString;
import com.legend.protocol.spec.LambdaFunction;
import com.legend.protocol.spec.PackageableElementPtr;
import com.legend.protocol.spec.PathLiteral;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * THE DATES OF A MILESTONED CLASS, as each upstream compiler checks them over a typed body (a function's, an M2M
 * property's expression): the type-checker's compile check, on the editions that hold each upstream's own rules. A
 * query's dates are the resolver's, on every edition, unchanged.
 *
 * <p>legend-pure's rules (FunctionExpressionProcessor, MilestoningDatesPropagationFunctions, GetAllValidator and their
 * siblings, 5.99.0): {@code all()} takes the dates of its class's strategy; a milestoned property is read with its
 * dates, or without where its owner's strategy gives them and a date reaches the read ({@link Reach}).
 * <ul>
 *   <li>On legend-pure's edition a date is known to reach it, through the forms its compiler follows one: the variable
 *       of a lambda written in a call of map, filter, exists or project whose source carries one; a source carries one
 *       that is such a variable, a dated {@code all()}, a milestoned read, or a filter or subType of one. A path and a
 *       graph-fetch tree have rules of their own.</li>
 *   <li>On lite's edition none is known not to: its resolver follows a date through every form it runs, so only a read
 *       of every version of an extent or a property, which has no one date, is refused (register
 *       milestoning-context-by-edition).</li>
 * </ul>
 *
 * <p>legend-engine's rule (MilestoningDatePropagationHelper.getMilestonedPropertyOwningType, 4.145.0): a milestoned
 * association end read without all its dates where the association has no other milestoned end is refused, whatever
 * the read's context: the date it would propagate is found through that other end.
 */
final class MilestoningChecks {

    private static final Set<FunctionId> SUB_TYPE = Set.of(FunctionId.of(Pure.SUB_TYPE__ANY_m__T_1),
            FunctionId.of(Pure.WHEN_SUB_TYPE__ANY_1__T_1), FunctionId.of(Pure.WHEN_SUB_TYPE__ANY_01__T_1),
            FunctionId.of(Pure.WHEN_SUB_TYPE__ANY_MANY__T_1));
    private static final FunctionId EXISTS = FunctionId.of(Pure.EXISTS__T_MANY__FUNCTION_1);

    /** Whether a date reaches a value, so that a milestoned property of it is read at one. */
    private enum Reach {
        DATED,
        /** Every version of an extent or a property: no one date. */
        VERSIONS,
        UNKNOWN
    }

    private final SpecCompiler specs;
    private final boolean engines;
    private final boolean pures;
    /** legend-pure's edition alone: a read is held to the forms its compiler follows a date through. */
    private final boolean followed;
    /** The model, or null where no class of it is temporal: no read is milestoned then. */
    private final @com.legend.base.Nullable ModelBuilder temporal;

    /** The rules one compile check holds over {@code specs}' model: {@code engines} legend-engine's own, {@code pures}
     *  legend-pure's own. */
    MilestoningChecks(SpecCompiler specs, boolean engines, boolean pures) {
        this.specs = specs;
        this.engines = engines;
        this.pures = pures;
        this.followed = pures && !engines;
        this.temporal = specs.ctx().index().filter(Temporal::anyTemporal).orElse(null);
    }

    /** Refuse the first thing in {@code tf}'s typed body the rules refuse. A relational set's or association's function
     *  holds no Pure of the user's; an M2M set's reads an extent lite wrote, with no dates, which is no call of theirs. */
    void check(TypedFunction tf, List<TypedSpec> body) {
        List<ValueSpecification> text = tf.body().orElse(List.of());
        if (tf.definition() instanceof com.legend.model.FunctionDefinition fd && fd.synthesizedFrom() != null) {
            if (fd.synthesizedFrom().relationalLanguage()) {
                return;
            }
            if (fd.synthesizedFrom().hat() == SynthHat.CLASS) {
                check(text, extentOf(text.get(text.size() - 1)), body, extentOf(body.get(body.size() - 1)));
                return;
            }
        }
        check(text, body);
    }

    /** The same over a program of the user's own, {@code text}, typed as {@code body}. */
    void check(List<ValueSpecification> text, List<TypedSpec> body) {
        check(text, null, body, null);
    }

    /** {@code written}, typed as {@code lites}: the extent lite wrote. */
    private void check(List<ValueSpecification> text, @com.legend.base.Nullable ValueSpecification written,
            List<TypedSpec> body, @com.legend.base.Nullable TypedGetAll lites) {
        if (followed) {
            writtenDates(text, Map.of(), written);
        }
        if (pures || (engines && temporal != null)) {
            for (TypedSpec spec : body) {
                walk(spec, Map.of(), lites);
            }
        }
    }

    private static @com.legend.base.Nullable TypedGetAll extentOf(TypedSpec spec) {
        return switch (spec) {
            case TypedGetAll all -> all;
            case TypedMap map -> extentOf(map.source());
            case TypedFilter filter -> extentOf(filter.source());
            default -> null;
        };
    }

    private static ValueSpecification extentOf(ValueSpecification text) {
        if (text instanceof AppliedFunction call) {
            CoreFn form = ResolvedNames.form(call).orElse(null);
            if (form == CoreFn.MAP || form == CoreFn.FILTER) {
                return extentOf(call.parameters().get(0));
            }
        }
        return text;
    }

    /** {@code vars}: what reaches each lambda variable in scope, one of which nothing is known left out; {@code lites}:
     *  the extent lite wrote. */
    private void walk(TypedSpec spec, Map<String, Reach> vars, @com.legend.base.Nullable TypedGetAll lites) {
        switch (spec) {
            case TypedGetAll all -> {
                if (pures && all != lites) {
                    extent(all);
                }
                dates(all.milestoning(), vars, lites);
            }
            case TypedPropertyAccess read -> {
                walk(read.source(), vars, lites);
                milestoned(read).ifPresent(target -> undated(read.source(), read.property(), target, 0, vars));
            }
            case TypedMilestonedAccess read -> {
                walk(read.source(), vars, lites);
                dates(read.dates(), vars, lites);
                if (!read.sweep()) {
                    milestoned(read).ifPresent(target ->
                            undated(read.source(), read.property(), target, read.dates().size(), vars));
                } else if (pures && read.dates().stream().anyMatch(TypedCLatestDate.class::isInstance)) {
                    throw refusal(CompileKind.PROPERTY_VERSIONS_IN_RANGE_LATEST);
                }
            }
            case TypedMap map -> {
                walk(map.source(), vars, lites);
                handed(map.source(), map.mapper(), vars, lites);
            }
            case TypedFilter filter -> {
                walk(filter.source(), vars, lites);
                handed(filter.source(), filter.predicate(), vars, lites);
            }
            case TypedProject project -> {
                walk(project.source(), vars, lites);
                for (TypedFuncCol col : project.columns()) {
                    if (col.argument() || !followed) {
                        handed(project.source(), col.fn(), vars, lites);
                    } else {
                        walk(col.fn(), vars, lites);
                    }
                }
            }
            case TypedNativeCall call when call.callee().id().equals(EXISTS)
                    && call.args().get(1) instanceof TypedLambda predicate -> {
                walk(call.args().get(0), vars, lites);
                handed(call.args().get(0), predicate, vars, lites);
            }
            case TypedLambda lambda -> body(lambda, bound(lambda, Reach.UNKNOWN, vars), lites);
            case TypedCLatestDate misplaced when pures -> throw refusal(CompileKind.LATEST_DATE_MISPLACED);
            default -> {
                if (pures) {
                    trees(spec, vars);
                }
                spec.children().forEach(child -> walk(child, vars, lites));
            }
        }
    }

    /** The dates of an extent or a milestoned read: the one place {@code %latest} is written. */
    private void dates(List<TypedSpec> dates, Map<String, Reach> vars, @com.legend.base.Nullable TypedGetAll lites) {
        for (TypedSpec date : dates) {
            if (!(date instanceof TypedCLatestDate)) {
                walk(date, vars, lites);
            }
        }
    }

    /** {@code lambda}, an argument of a call over {@code source} that hands on what reaches it. */
    private void handed(TypedSpec source, TypedLambda lambda, Map<String, Reach> vars,
            @com.legend.base.Nullable TypedGetAll lites) {
        body(lambda, bound(lambda, reach(source, vars), vars), lites);
    }

    private void body(TypedLambda lambda, Map<String, Reach> vars, @com.legend.base.Nullable TypedGetAll lites) {
        boolean path = followed && lambda.parameters().equals(List.of(PathLiteral.VARIABLE));
        for (TypedSpec statement : lambda.body()) {
            if (path) {
                path(statement, vars);
            } else {
                walk(statement, vars, lites);
            }
        }
    }

    /** {@code vars} within {@code lambda}, its parameters reached by {@code reach}. As legend-pure's compiler has it, on
     *  its edition a name a date reaches keeps it while a lambda that hands none on binds the name again. */
    private Map<String, Reach> bound(TypedLambda lambda, Reach reach, Map<String, Reach> vars) {
        if (temporal == null || (reach != Reach.DATED && (followed || vars.isEmpty() && reach == Reach.UNKNOWN))) {
            return vars;
        }
        Map<String, Reach> out = new HashMap<>(vars);
        lambda.parameters().forEach(name -> out.put(name, reach));
        return out;
    }

    /** What reaches {@code source}, itself checked: the date it was read at, every version, or not known. */
    private Reach reach(TypedSpec source, Map<String, Reach> vars) {
        return switch (source) {
            case TypedVariable v -> vars.getOrDefault(v.name(), Reach.UNKNOWN);
            case TypedGetAll all when all.versionSweep() -> Reach.VERSIONS;
            case TypedGetAll all -> all.forEachDate() || all.milestoning().isEmpty() ? Reach.UNKNOWN : Reach.DATED;
            case TypedPropertyAccess read when milestoned(read).isPresent() -> reach(read.source(), vars);
            case TypedMilestonedAccess read -> read.sweep() ? Reach.VERSIONS : Reach.DATED;
            case TypedFilter filter -> reach(filter.source(), vars);
            case TypedNativeCall call when SUB_TYPE.contains(call.callee().id()) -> reach(call.args().get(0), vars);
            default -> Reach.UNKNOWN;
        };
    }

    /** {@code all()}, {@code allVersions()} and {@code allVersionsInRange()}: the dates their class's strategy takes. */
    private void extent(TypedGetAll all) {
        if (all.forEachDate()) {
            return;
        }
        if (all.versionSweep()) {
            MilestoningStrategy strategy = strategy(all.classFqn()).orElse(null);
            if (all.milestoning().isEmpty()) {
                if (strategy == null) {
                    throw refusal(CompileKind.ALL_VERSIONS_NOT_TEMPORAL,
                            com.legend.protocol.Protocol.splitFqn(all.classFqn())[1]);
                }
            } else if (strategy == null || strategy == MilestoningStrategy.BITEMPORAL) {
                throw refusal(CompileKind.ALL_VERSIONS_IN_RANGE_TYPE);
            } else if (all.milestoning().stream().anyMatch(TypedCLatestDate.class::isInstance)) {
                throw refusal(CompileKind.ALL_VERSIONS_IN_RANGE_LATEST);
            }
        } else if (!followed) {
            allDates(all.classFqn(), all.milestoning().size());
        }
    }

    /** legend-pure counts a date of {@code all()} written as a constant or a variable, and none given as a call
     *  (GetAllValidator). Asked of the text, which has the variable where the typed body may have a let's value.
     *  {@code classes}: the lets in scope that hold a class; {@code lites}: the extent lite wrote. */
    private void writtenDates(List<ValueSpecification> statements, Map<String, String> classes,
            @com.legend.base.Nullable ValueSpecification lites) {
        Map<String, String> scope = classes;
        int last = statements.size() - 1;
        for (int i = 0; i <= last; i++) {
            ValueSpecification statement = statements.get(i);
            writtenDates(statement, scope, lites);
            CString let = i < last ? SourceSubst.letName(statement) : null;
            if (let != null) {
                scope = holding(scope, let.value(), classIn(((AppliedFunction) statement).parameters().get(1), scope));
            }
        }
    }

    private void writtenDates(ValueSpecification text, Map<String, String> classes,
            @com.legend.base.Nullable ValueSpecification lites) {
        if (text instanceof LambdaFunction lambda) {
            Map<String, String> scope = classes;
            for (Variable parameter : lambda.parameters()) {
                scope = holding(scope, parameter.name(), null);
            }
            writtenDates(lambda.body(), scope, lites);
            return;
        }
        if (text instanceof AppliedFunction call && call != lites && !call.parameters().isEmpty()) {
            List<ValueSpecification> given = call.parameters();
            String extent = classIn(given.get(0), classes);
            if (extent != null && ResolvedNames.form(call).orElse(null) == CoreFn.GET_ALL) {
                allDates(extent, (int) given.subList(1, given.size()).stream().filter(d -> d instanceof CDate
                        || d instanceof CLatestDate || d instanceof Variable).count());
            }
        }
        for (ValueSpecification child : text.children()) {
            writtenDates(child, classes, lites);
        }
    }

    /** The class {@code value} names, itself or by a let that holds it. */
    private static @com.legend.base.Nullable String classIn(ValueSpecification value, Map<String, String> classes) {
        return value instanceof PackageableElementPtr named ? named.fullPath()
                : value instanceof Variable let ? classes.get(let.name()) : null;
    }

    private static Map<String, String> holding(Map<String, String> classes, String name,
            @com.legend.base.Nullable String held) {
        if (held == null && !classes.containsKey(name)) {
            return classes;
        }
        Map<String, String> out = new HashMap<>(classes);
        if (held == null) {
            out.remove(name);
        } else {
            out.put(name, held);
        }
        return out;
    }

    /** {@code all()} of {@code classFqn} given {@code dates} dates. */
    private void allDates(String classFqn, int dates) {
        MilestoningStrategy strategy = strategy(classFqn).orElse(null);
        String name = com.legend.protocol.Protocol.splitFqn(classFqn)[1];
        if (strategy == null && dates != 0) {
            throw refusal(CompileKind.NOT_TEMPORAL_ALL_DATES, name);
        }
        if (strategy != null && dates != strategy.dates().size()) {
            throw refusal(CompileKind.TEMPORAL_ALL_DATES, name, strategy.stereotype(),
                    String.join(",", strategy.dates()));
        }
    }

    /** {@code source}'s milestoned {@code property}, of a class of strategy {@code target}, read with {@code given}
     *  dates: refused where they are not all and what is missing is not its owner's to give, or does not reach it. */
    private void undated(TypedSpec source, String property, MilestoningStrategy target, int given,
            Map<String, Reach> vars) {
        if (given == target.dates().size() || !(source.info().type() instanceof Type.ClassType owner)) {
            return;
        }
        if (engines) {
            AssociationDefinition association = specs.ctx().findAssociationOf(owner.fqn(), property).orElse(null);
            if (association != null && !otherEndMilestoned(association, property)) {
                throw refusal(CompileKind.MILESTONED_END_NO_DATE, property);
            }
        }
        if (pures) {
            missing(owner.fqn(), property, target, given, reach(source, vars));
        }
    }

    private void missing(String owner, String property, MilestoningStrategy target, int given, Reach reach) {
        // the forms legend-pure generates on the class that declares the property (MilestoningStereotypeEnum)
        MilestoningStrategy owners = strategy(declaring(owner, property)).orElse(null);
        if (given == 0 ? owners != target && owners != MilestoningStrategy.BITEMPORAL : owners == null) {
            throw refusal(CompileKind.MILESTONED_PROPERTY_DATES, property, target.stereotype(),
                    String.join(", ", target.dates()));
        }
        if (followed ? reach != Reach.DATED : reach == Reach.VERSIONS) {
            throw refusal(CompileKind.MILESTONED_PROPERTY_NO_CONTEXT, property, String.join(", ", target.dates()));
        }
    }

    /** A PATH's steps ({@code #/Product/classification/type#}) by legend-pure's rule of one (PathProcessor, then the
     *  match of each step's arguments): a date reaches a step to a businesstemporal class alone, from the call the path
     *  is an argument of or from the step before; a step to a class of another strategy writes its own.
     *  Answers whether a date reaches the step after. */
    private boolean path(TypedSpec step, Map<String, Reach> vars) {
        return switch (step) {
            case TypedVariable root -> reach(root, vars) == Reach.DATED;
            case TypedPropertyAccess read -> {
                boolean reached = path(read.source(), vars);
                yield milestoned(read).map(target -> pathStep(read.property(), target, 0, reached)).orElse(false);
            }
            case TypedMilestonedAccess read -> {
                boolean reached = path(read.source(), vars);
                yield !read.sweep() && milestoned(read).map(target ->
                        pathStep(read.property(), target, read.dates().size(), reached)).orElse(false);
            }
            default -> {
                walk(step, Map.of(), null);
                yield false;
            }
        };
    }

    private static boolean pathStep(String property, MilestoningStrategy target, int given, boolean reached) {
        if (target == MilestoningStrategy.BUSINESS && given == 0) {
            if (!reached) {
                throw refusal(CompileKind.MILESTONED_PROPERTY_NO_CONTEXT, property, "businessDate");
            }
        } else if (given != target.dates().size()) {
            throw refusal(CompileKind.PATH_PROPERTY_ARGUMENTS, property, String.valueOf(target.dates().size()));
        }
        return target == MilestoningStrategy.BUSINESS || reached;
    }

    /** A graph-fetch tree's milestoned steps, each held as a read is; on legend-pure's edition, written with all its
     *  dates (RootGraphFetchTreeProcessor). */
    private void trees(TypedSpec spec, Map<String, Reach> vars) {
        switch (spec) {
            case TypedGraphFetch fetch when fetch.info().type() instanceof Type.ClassType root ->
                    tree(root.fqn(), fetch.tree(), reach(fetch.source(), vars));
            case TypedSerialize serialize when serialize.source().info().type() instanceof Type.ClassType root ->
                    tree(root.fqn(), serialize.tree(), Reach.UNKNOWN);
            case TypedGraphTreeValue value -> tree(value.rootClass(), value.tree(), Reach.UNKNOWN);
            default -> {
            }
        }
    }

    private void tree(String classFqn, List<TypedGraphTree> nodes, Reach reach) {
        for (TypedGraphTree node : nodes) {
            if (node.subTypeFqn() != null) {
                tree(node.subTypeFqn(), node.children(), reach);
                continue;
            }
            Property property = specs.ctx().findProperty(classFqn, node.property()).orElse(null);
            if (property == null || !(property.type() instanceof Type.ClassType target)) {
                continue;
            }
            MilestoningStrategy strategy = strategy(target.fqn()).orElse(null);
            boolean plain = !(property instanceof Property.Derived) && !node.sweep();
            boolean dated = strategy != null && node.args().size() == strategy.dates().size();
            if (plain && strategy == null && !node.args().isEmpty()) {
                throw refusal(CompileKind.TREE_PROPERTY_ARGUMENTS, node.property(), String.join(",",
                        node.args().stream().map(a -> "_:" + a.info().type().typeName() + "["
                                + a.info().multiplicity().text() + "]").toList()));
            }
            if (plain && strategy != null && !dated) {
                if (followed || node.args().size() > strategy.dates().size()) {
                    throw refusal(CompileKind.MILESTONED_TREE_DATES, node.property(), String.join(",", strategy.dates()));
                }
                missing(classFqn, node.property(), strategy, node.args().size(), reach);
            }
            tree(target.fqn(), node.children(), node.sweep() ? Reach.VERSIONS : dated ? Reach.DATED
                    : plain && strategy != null ? reach : Reach.UNKNOWN);
        }
    }

    private Optional<MilestoningStrategy> milestoned(TypedSpec read) {
        return temporal != null && read.info().type() instanceof Type.ClassType target ? strategy(target.fqn())
                : Optional.empty();
    }

    private Optional<MilestoningStrategy> strategy(String classFqn) {
        return temporal == null ? Optional.empty() : Optional.ofNullable(Temporal.strategyOf(specs.ctx(), classFqn));
    }

    /** The class of {@code classFqn}'s hierarchy that declares {@code property} or that an association gives it to, in
     *  the order {@link com.legend.compiler.element.ModelContext#findProperty} looks. */
    private String declaring(String classFqn, String property) {
        TypedClass owner = specs.ctx().findClass(classFqn).orElse(null);
        if (owner != null && owner.properties().stream().noneMatch(p -> p.name().equals(property))) {
            for (String sup : owner.superClassFqns()) {
                if (specs.ctx().findProperty(sup, property).isPresent()) {
                    return declaring(sup, property);
                }
            }
        }
        return classFqn;
    }

    /** Whether {@code association} has a milestoned end other than {@code property}. */
    private boolean otherEndMilestoned(AssociationDefinition association, String property) {
        for (AssociationDefinition.AssociationEndDefinition end : List.of(association.property1(),
                association.property2())) {
            if (!end.propertyName().equals(property)
                    && end.targetClass() instanceof com.legend.protocol.TypeExpression.NameRef nr
                    && strategy(nr.name()).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private static ModelException refusal(CompileKind kind, String... operands) {
        return new ModelException(LegendCompileException.Phase.TYPE, kind, List.of(operands));
    }
}
