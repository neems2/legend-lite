// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.NativeFn;
import com.legend.builtin.Pure;
import com.legend.compiler.NameResolver;
import com.legend.compiler.ResolvedNames;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedCFloat;
import com.legend.compiler.spec.typed.TypedCInteger;
import com.legend.compiler.spec.typed.TypedCString;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedUserCall;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.platform.CoreFn;
import com.legend.protocol.spec.ValueSpecification;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The operations that type ({@link Operations}): each is the type-checker's rule for the call it states, over operands
 * typed already, the rule the syntax walker ends in for the same call. A function written in place was typed over
 * variables that have their rows' type; the call's rule closes it against the type its parameter declares
 * ({@link Overloads#closed}).
 *
 * <p>{@code env}: what is in scope of the function that is written, its parameters.
 */
final class TypedOperations extends Operations {

    private static final ExprType STRING = ExprType.one(Type.Primitive.STRING);
    private static final ExprType INTEGER = ExprType.one(Type.Primitive.INTEGER);
    private static final ExprType FLOAT = ExprType.one(Type.Primitive.FLOAT);
    private static final ExprType BOOLEAN = ExprType.one(Type.Primitive.BOOLEAN);

    private final Typer t;
    private final Env env;

    TypedOperations(Typer t, Env env) {
        this.t = t;
        this.env = env;
    }

    // ---- values

    @Override
    public TypedSpec text(String value) {
        return new TypedCString(value, STRING);
    }

    @Override
    public TypedSpec whole(Number value) {
        return new TypedCInteger(value, INTEGER);
    }

    @Override
    public TypedSpec real(double value) {
        return new TypedCFloat(value, null, FLOAT);
    }

    @Override
    public TypedSpec truth(boolean value) {
        return new TypedCBoolean(value, BOOLEAN);
    }

    @Override
    public TypedSpec enumValue(String enumeration, String value) {
        return t.enumValue(enumeration, value);
    }

    @Override
    public TypedSpec many(List<TypedSpec> values) {
        return t.collectionOf(values.size(), values::get);
    }

    @Override
    public TypedSpec classOf(String classFqn) {
        return t.classReference(classFqn);
    }

    @Override
    public TypedSpec type(String name) {
        return t.typeRef(NameResolver.builtTypeName(name));
    }

    @Override
    public TypedSpec written(ValueSpecification code, List<TypedSpec> variables) {
        return t.typeBody(code, over(variables), Expected.infer());
    }

    @Override
    public TypedSpec standing(ValueSpecification code, Map<String, Standing> names) {
        Env scope = env;
        for (Standing standing : names.values()) {
            scope = over(scope, standing.row());
        }
        for (Map.Entry<String, Standing> name : names.entrySet()) {
            scope = scope.standing(name.getKey(), name.getValue());
        }
        return t.typeBody(code, scope, Expected.infer());
    }

    /** What is in scope of an expression over {@code variables}. */
    private Env over(List<TypedSpec> variables) {
        Env scope = env;
        for (TypedSpec variable : variables) {
            scope = over(scope, variable);
        }
        return scope;
    }

    private static Env over(Env scope, TypedSpec variable) {
        TypedVariable named = (TypedVariable) variable;
        return scope.with(named.name(), named.info());
    }

    // ---- variables

    @Override
    public TypedSpec parameter(String name) {
        return new TypedVariable(name, env.lookup(name).orElseThrow(
                () -> new IllegalStateException("the function has no parameter '" + name + "'")));
    }

    @Override
    public TypedSpec oneOf(String name, TypedSpec values) {
        Type type = values.info().type();
        Type.RelationType row = Type.relationSchema(type);
        return new TypedVariable(name, ExprType.one(row != null ? row : type));
    }

    @Override
    public TypedSpec groupOf(String name, TypedSpec value) {
        return new TypedVariable(name, new ExprType(value.info().type(), Multiplicity.Bounded.ZERO_MANY));
    }

    // ---- reads and calls

    @Override
    public TypedSpec read(TypedSpec of, String name) {
        return t.memberOf(of, name);
    }

    @Override
    public TypedSpec trusted(TypedSpec value) {
        return t.trusted(value);
    }

    @Override
    public TypedSpec call(String function, List<String> referents, List<TypedSpec> args) {
        TypedSpec typed = formed(function, referents, args);
        // two calls of a function of the model are two evaluations, however alike
        return typed instanceof TypedUserCall made && made.origin() == null ? made.withOrigin(new Object()) : typed;
    }

    /** The call by the rule of the form it is; an ordinary call's where it is none, or not over values. */
    private TypedSpec formed(String function, List<String> referents, List<TypedSpec> args) {
        CoreFn form = ResolvedNames.form(function, referents).orElse(null);
        if (form == null) {
            return generic(function, referents, args);
        }
        int n = args.size();
        return switch (form) {
            case TYPE_AS_DECLARED, CAST_AS_DECLARED -> n == 1 || n == 2 && args.get(1) instanceof TypedTypeRef
                    ? t.asDeclared(function, t.checkGenericTyped(function, referents, args), null)
                    : generic(function, referents, args);
            case CAST, TO, TO_MANY -> t.cast(t.checkGenericTyped(function, referents, args), function, null);
            case CONCATENATE -> n == 2 ? ConcatenateChecker.of(t, args.get(0), args.get(1),
                    both -> t.checkGenericTyped(function, referents, both)) : generic(function, referents, args);
            case GET_ALL -> GetAllChecker.of(t.checkGenericTyped(function, referents, args));
            case LIMIT, TAKE -> n == 2 && args.get(1) instanceof TypedCollection bound && bound.elements().isEmpty()
                    ? args.get(0) : SlicingChecker.of(t, form, t.checkGenericTyped(function, referents, args));
            case DROP, SLICE -> SlicingChecker.of(t, form, t.checkGenericTyped(function, referents, args));
            case SELECT -> SelectChecker.of(t.checkGenericTyped(function, referents, args));
            case DISTINCT -> DistinctChecker.of(t, platformForm(function, referents, "distinct", args));
            case ASC -> SortChecker.sortInfo(t.checkGenericTyped(function, referents, args), true);
            case DESC -> SortChecker.sortInfo(t.checkGenericTyped(function, referents, args), false);
            case SORT_BY -> SortChecker.sortBy(t.checkGenericTyped(function, referents, args), true, null);
            case SORT_BY_REVERSED -> SortChecker.sortBy(t.checkGenericTyped(function, referents, args), false, null);
            case LET -> throw LetChecker.malformed(n);
            case SOURCE_URL -> throw SourceUrlChecker.noUrl();
            case TABLE_REFERENCE, IF, NEW, FILTER, MAP, LEGACY_NAVIGATE, GROUP_BY, AGGREGATE, EXTEND, PROJECT, JOIN,
                    DEACTIVATE, GET_RELATIONAL_CSV_DATA, GENERATE_TEST_DATA, GENERATE_SEED_DATA_STRING,
                    PLAN_TEST_DATA_GENERATION, MAY_EXECUTE_ALLOY_TEST, MAY_EXECUTE_LEGEND_TEST, VALIDATE, TABLE_TO_TDS,
                    SORT, RENAME, EMPTY_FIRST, EMPTY_LAST, WITHOUT, READ, LATEST, AS_OF, FOR_VECTOR_JSON,
                    GROUP_BY_WITH_WINDOW_SUBSET, AS_OF_JOIN, MATCH, EVAL, TDS, FLATTEN, PIVOT, COLUMNS,
                    TO_JSON, TDS_TO_JSON_KV, GET_ALL_FOR_EACH_DATE, GET_ALL_VERSIONS,
                    GET_ALL_VERSIONS_IN_RANGE, FROM, WRITE, DELETE, UPDATE, MERGE, FOLD, NAVIGATE, ROUTE, INLINE_VIEW,
                    RECURSE, STAGE, IS_DISTINCT, GRAPH_FETCH, GRAPH_FETCH_CHECKED, SERIALIZE, OVER,
                    RELATION_EMPTY, RELATION_NOT_EMPTY, ROW_COUNT_EQUAL, ROW_COUNT_GREATER_THAN,
                    ROW_COUNT_GREATER_THAN_EQUAL, ROW_COUNT_LOWER_THAN, ROW_COUNT_LOWER_THAN_EQUAL,
                    ROWS_WITH_EMPTY_COLUMN, ROWS_WITH_NON_EMPTY_COLUMN, ROWS_WITH_NEGATIVE_VALUE,
                    ROWS_WITH_VALUE_OUTSIDE_RANGE, ROWS_WITH_COLUMN_LONGER_THAN,
                    ROWS_WITH_COLUMN_DIFFERS_FROM_PATTERN, ASSERT_RELATION_EMPTY, ASSERT_RELATION_NOT_EMPTY ->
                    generic(function, referents, args);
        };
    }

    /** An ordinary call: the overload its arguments choose, applied to them. */
    private TypedSpec generic(String function, List<String> referents, List<TypedSpec> args) {
        Application a = t.checkGenericTyped(function, referents, args);
        return NativeFn.TyperForm.of(a.chosen().id()).orElse(null) == NativeFn.TyperForm.UNION ? union(a)
                : t.applied(a, env);
    }

    /** The arguments of a call of {@code form}, its full name read as the platform's own. */
    private Application platformForm(String function, List<String> referents, String form, List<TypedSpec> args) {
        if (!ResolvedNames.full(function)) {
            return t.checkGenericTyped(function, referents, args);
        }
        NameResolver.CallNames named = NameResolver.builtCallNames(form, args.size());
        return t.checkGenericTyped(named.function(), named.referents(), args);
    }

    /** {@code union(a, b)}: the distinct values of both, one collection after the other. */
    private TypedSpec union(Application a) {
        TypedSpec all = a.args().get(0);
        for (TypedSpec other : a.args().get(1) instanceof TypedCollection list ? list.elements()
                : List.of(a.args().get(1))) {
            all = ConcatenateChecker.of(t, all, other, both -> t.checkGenericTyped(
                    Pure.CONCATENATE__T_MANY__T_MANY.qualifiedName(), List.of(), both));
        }
        return DistinctChecker.of(t, t.checkGenericTyped(Pure.DISTINCT__T_MANY.qualifiedName(), List.of(),
                List.of(all)));
    }

    @Override
    public TypedSpec handed(String className, TypedSpec value, String setId, @Nullable Handoff handoff) {
        return t.cast(className, value, setId, handoff);
    }

    // ---- one of two values

    @Override
    public TypedSpec either(TypedSpec condition, TypedSpec then, TypedSpec otherwise) {
        NameResolver.CallNames named = NameResolver.builtCallNames("if", 3);
        return IfChecker.of(t, IfChecker.condition(t, condition,
                t.functionCandidates(named.function(), named.referents())), then, Optional.of(otherwise));
    }

    @Override
    public TypedSpec after(List<TypedSpec> failures, TypedSpec value) {
        List<TypedSpec> body = new ArrayList<>(failures);
        body.add(value);
        TypedSpec refusing = IfChecker.failThenValue(body);
        if (refusing == null) {
            throw new IllegalStateException("a branch states neither a value nor failures before one");
        }
        return refusing;
    }

    // ---- rows

    @Override
    public TypedSpec table(String store, String table) {
        return TableReferenceChecker.check(t, TableReferenceChecker.named(store, null, table));
    }

    @Override
    public TypedSpec filter(TypedSpec rows, Function condition) {
        Application applied = over("filter", rows, function(condition));
        return new TypedFilter(applied.args().get(0), Args.lambda(applied, 1), applied.out(),
                TypedFilter.Stamp.NONE);
    }

    @Override
    public TypedSpec map(TypedSpec values, Function each) {
        return MapChecker.of(t, over("map", values, function(each)));
    }

    @Override
    public TypedSpec project(TypedSpec rows, List<Column> columns) {
        return ProjectChecker.of(over("project", rows, columns(columns)), Map.of());
    }

    @Override
    public TypedSpec extend(TypedSpec rows, List<Column> columns) {
        Application applied = over("extend", rows, columns(columns));
        return new TypedExtend(applied.args().get(0), Args.funcCols(applied.args().get(1)), applied.out());
    }

    @Override
    public TypedSpec select(TypedSpec rows, List<String> columns) {
        return platform("select", List.of(rows, t.colSpecsNamed(columns, at -> false)));
    }

    @Override
    public TypedSpec distinct(TypedSpec rows) {
        return platform("distinct", List.of(rows));
    }

    @Override
    public TypedSpec distinct(TypedSpec rows, List<String> columns) {
        return platform("distinct", List.of(rows, t.colSpecsNamed(columns, at -> false)));
    }

    @Override
    public TypedSpec groupBy(TypedSpec rows, List<Column> keys, List<Column> aggregates) {
        return GroupByChecker.of(t.checkWritten(Pure.Lite.GROUP_BY_COMPUTED_KEYS, List.of(),
                Arrays.asList(rows, null, null), Arrays.asList(null, columns(keys), columns(aggregates))));
    }

    @Override
    public TypedSpec aggregate(TypedSpec rows, List<Column> aggregates) {
        return AggregateChecker.of(over("aggregate", rows, columns(aggregates)));
    }

    @Override
    public TypedSpec joinSlot(TypedSpec rows, String slot, @Nullable String frame, TypedSpec target,
            Function condition) {
        return JoinChecker.slotOf(t, slot, frame, () -> rows, thunk(target), closing(condition));
    }

    @Override
    public TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent, TypedSpec target,
            Function condition, @Nullable String setId) {
        return NavigateChecker.legacyOf(t, NavigateChecker.legacySignature(
                        t.functionCandidates(Pure.Lite.LEGACY_NAVIGATE, List.of()), setId == null ? 4 : 5),
                slot, frame, setId, () -> rows, thunk(extent), () -> target, closing(condition));
    }

    @Override
    public TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent,
            List<Route> routes) {
        return NavigateChecker.legacyRoutesOf(t, NavigateChecker.legacySignature(
                        t.functionCandidates(Pure.Lite.LEGACY_NAVIGATE, List.of()), 3),
                NavigateChecker.routeSignature(t), slot, frame, () -> rows, thunk(extent), routes.size(), at -> {
                    Route route = routes.get(at);
                    return new Part.Route(route::target, route::rows, closing(route.condition()));
                });
    }

    @Override
    public TypedSpec associated(TypedSpec source, TypedSpec target, TypedSpec sourceRows, TypedSpec targetRows,
            Function condition) {
        return t.applied(t.checkWritten(Pure.Lite.LEGACY_ASSOC_PREDICATE, List.of(),
                Arrays.asList(source, target, sourceRows, targetRows, null),
                Arrays.asList(null, null, null, null, function(condition))), env);
    }

    // ---- instances

    @Override
    public TypedSpec instance(String classFqn, List<Line> lines) {
        if (JsonChecker.isArray(t, classFqn)) {
            return array(lines);
        }
        return NewChecker.written(t, classFqn, lines, this, env);
    }

    /** A JSON array, by its elements ({@link JsonChecker#newInstance}'s rule). */
    private TypedSpec array(List<Line> lines) {
        TypedSpec elements = null;
        for (Line line : lines) {
            if (elements == null && line.property().equals("values")) {
                elements = value(line);
            }
        }
        return platform("cast", List.of(
                exact("meta::pure::functions::variant::convert::toVariant",
                        List.of(elements == null ? many(List.of()) : elements)),
                t.typeRef(com.legend.compiler.element.type.PlatformTypes.JSON_ARRAY)));
    }

    @Override
    public TypedSpec instances(TypedSpec rows, TypedSpec row, String classFqn, List<Line> lines) {
        TypedVariable of = (TypedVariable) row;
        TypedSpec built = NewChecker.written(t, classFqn, lines, this, env);
        return MapChecker.ofRows(rows, Overloads.lambda(List.of(of.name()),
                List.of(new Type.Param(of.info().type(), of.info().multiplicity())), List.of(built)));
    }

    /** The value of a construction's {@code line}, where a person's expression stands alone as a record's field does. */
    TypedSpec value(Line line) {
        return line.value() != null ? line.value().written()
                : t.synthRecordField(t.takenUp(java.util.Objects.requireNonNull(line.code())), over(line.variables()));
    }

    // ---- functions written in place

    private Application over(String form, TypedSpec rows, Part.Slot written) {
        NameResolver.CallNames named = NameResolver.builtCallNames(form, 2);
        return t.checkWritten(named.function(), named.referents(), Arrays.asList(rows, null),
                Arrays.asList(null, written));
    }

    private Part.Slot function(Function function) {
        return new Part.Lambda(function.variables().size(), function.variables().isEmpty(),
                TypedOperations::alone, closing(function));
    }

    private Part.Slot columns(List<Column> columns) {
        List<Part.Column> stated = new ArrayList<>(columns.size());
        for (Column column : columns) {
            stated.add(new Part.Column(column.name(), closing(column.value()),
                    column.reduced() == null ? null : closing(column.reduced())));
        }
        return new Part.Columns(stated, true,
                () -> columns.isEmpty() ? t.colSpecsNamed(List.of(), at -> false) : alone());
    }

    private Part.Function closing(Function function) {
        return (against, b) -> t.closed(function.variables(), function.value(), against, b);
    }

    private Part.Function thunk(TypedSpec value) {
        return (against, b) -> t.closed(List.of(), value, against, b);
    }

    private static TypedSpec alone() {
        throw new IllegalStateException("a function of a generated function stands outside a call");
    }
}
