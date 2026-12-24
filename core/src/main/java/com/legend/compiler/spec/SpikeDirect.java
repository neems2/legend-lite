package com.legend.compiler.spec;

import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.Property;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.Evaluation;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedCInteger;
import com.legend.compiler.spec.typed.TypedCString;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedNewInstance;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.model.SetId;
import com.legend.protocol.spec.AppliedFunction;
import com.legend.protocol.spec.AppliedProperty;
import com.legend.protocol.spec.CBoolean;
import com.legend.protocol.spec.CInteger;
import com.legend.protocol.spec.CString;
import com.legend.protocol.spec.ColSpec;
import com.legend.protocol.spec.LambdaFunction;
import com.legend.protocol.spec.NewInstance;
import com.legend.protocol.spec.PackageableElementPtr;
import com.legend.protocol.spec.PureCollection;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;
import java.util.*;

/** SCRATCH SPIKE, never committed: a relational set's function built directly as typed nodes where it can be. */
@SuppressWarnings("NullAway")
final class SpikeDirect {

    record Line(String key, ValueSpecification written, boolean local) { }

    record Plain(TypedFunction fn, ValueSpecification rows, String classFqn, NewInstance made, List<Line> lines, String row) { }

    static final Multiplicity ONE = Multiplicity.Bounded.ONE;
    static final ExprType BOOL = new ExprType(Type.Primitive.BOOLEAN, ONE);
    static final String EQUAL = "meta::pure::functions::boolean::equal";
    static final String AND = "meta::pure::functions::boolean::and";
    static final String OR = "meta::pure::functions::boolean::or";
    static final String NOT = "meta::pure::functions::boolean::not";
    static final String IF = "meta::pure::functions::lang::if";

    static final class C {
        final Map<ValueSpecification, TypedSpec> joins = new java.util.HashMap<>();
        boolean inJoins;
        @com.legend.base.Nullable List<com.legend.compiler.spec.typed.TypedRefusal> met;
        Typer t;
        ModelContext ctx;
        TypedFunction trustOne, equal, and, or, not, nav3, nav4, nav5, route, typeAs;
        final Map<String, TypedTableReference> tables = new HashMap<>();
        final Map<String, TypedSpec> extents = new HashMap<>();
        Env scope;
        /** a row type's columns by name, once it has been asked a few times: a set's constructor reads its row once a line */
        final IdentityHashMap<Type.RelationType, Map<String, Type.Column>> byName = new IdentityHashMap<>();
        final IdentityHashMap<Type.RelationType, int[]> asked = new IdentityHashMap<>();

        Type.Column column(Type.RelationType rel, String name) {
            List<Type.Column> columns = rel.columns();
            if (columns.size() > 8) {
                Map<String, Type.Column> index = byName.get(rel);
                if (index == null) {
                    int[] n = asked.computeIfAbsent(rel, k -> new int[1]);
                    if (++n[0] > 2) {
                        index = new HashMap<>();
                        for (Type.Column col : columns) {
                            index.putIfAbsent(col.name(), col);
                        }
                        byName.put(rel, index);
                    }
                }
                if (index != null) {
                    return index.get(name);
                }
            }
            for (Type.Column col : columns) {
                if (col.name().equals(name)) {
                    return col;
                }
            }
            return null;
        }
    }

    private final C c = new C();

    SpikeDirect(Typer t, ModelContext ctx) {
        c.t = t;
        c.ctx = ctx;
    }

    static TypedFunction fn(ModelContext ctx, String name, int arity) {
        return ctx.findFunction(name).stream().filter(f -> f.parameters().size() == arity).findFirst().orElseThrow(
                () -> new IllegalStateException("no " + name + "/" + arity));
    }

    /** {@code fn} built directly, or null where it is not rows mapped to one construction or a part of it raises. */
    CompiledFunction tryBuild(TypedFunction fn, List<com.legend.compiler.spec.typed.TypedRefusal> refused) {
        Plain p = plain(fn);
        if (p == null) {
            why = "not rows mapped to one construction";
            return null;
        }
        return guarded(fn, () -> build(p, c));
    }

    /** The set's function built from its record, no Pure read; null where the record holds a shape this does not
     *  build, and the set is then typed from its written Pure. */
    CompiledFunction fromRecord(TypedFunction fn, com.legend.model.SetBody set, Object origin) {
        return guarded(fn, () -> build(set, origin, c));
    }

    private CompiledFunction guarded(TypedFunction fn, java.util.function.Supplier<TypedSpec> build) {
        if (c.trustOne == null) {
            c.trustOne = fn(c.ctx, Pure.Lite.TRUST_ONE, 1);
            c.equal = fn(c.ctx, EQUAL, 2);
            c.and = fn(c.ctx, AND, 2);
            c.or = fn(c.ctx, OR, 2);
            c.not = fn(c.ctx, NOT, 1);
            c.nav3 = fn(c.ctx, Pure.Lite.LEGACY_NAVIGATE, 3);
            c.nav4 = fn(c.ctx, Pure.Lite.LEGACY_NAVIGATE, 4);
            c.nav5 = fn(c.ctx, Pure.Lite.LEGACY_NAVIGATE, 5);
            c.route = fn(c.ctx, Pure.Lite.ROUTE, 3);
            c.typeAs = fn(c.ctx, Pure.Lite.TYPE_AS_DECLARED, 2);
        }
        List<com.legend.compiler.spec.typed.TypedRefusal> met = new ArrayList<>();
        try {
            c.scope = Env.empty().withSetFunction(met);
            c.met = met;
            c.inJoins = false;
            TypedSpec body = c.t.inFunctionScope(fn, build);
            if (!met.isEmpty()) {
                why = "a refused property";
                return null;
            }
            c.t.requireConforms(body.info(), new ExprType(fn.returnType(), fn.returnMultiplicity()));
            return new CompiledFunction(fn, List.of(body));
        } catch (RuntimeException e) {
            String m = String.valueOf(e.getMessage());
            why = e.getClass().getSimpleName() + ": " + m.substring(0, Math.min(70, m.length())).replaceAll("'[^']*'", "'..'");
            return null;
        }
    }

    static TypedSpec build(com.legend.model.SetBody set, Object origin, C c) {
        Env scope = c.scope;
        TypedSpec source = rows(set.rows(), scope, c);
        Type.RelationType rows = Type.relationSchema(source.info().type());
        if (rows == null) {
            throw new IllegalStateException("rows of no relation");
        }
        ExprType rowType = new ExprType(rows, ONE);
        TypedVariable row = new TypedVariable("row", rowType);
        Env env = scope.with("row", rowType);
        Map<String, TypedSpec> properties = new LinkedHashMap<>();
        for (com.legend.model.SetBody.Line line : set.lines()) {
            TypedSpec value;
            Property prop;
            if (line instanceof com.legend.model.SetBody.Read read) {
                prop = declared(set, line, c);
                Type.Column col = c.column(rows, read.column().column());
                // a column of the property's own type is read as it is; any other asks the normalizer
                ValueSpecification converted = col != null && col.type().equals(prop.type())
                        ? null : set.source().converted(read.column());
                if (converted != null) {
                    value = expr(converted, env, c);
                } else {
                    if (col == null) {
                        throw new IllegalStateException("a read of no column");
                    }
                    value = new TypedPropertyAccess(row, read.column().column(), new ExprType(col.type(), col.multiplicity()));
                    if (prop.multiplicity().equals(ONE)) {
                        value = new TypedNativeCall(c.trustOne, List.of(value), new ExprType(value.info().type(), ONE), null);
                    }
                }
            } else {
                com.legend.model.SetBody.Written written = (com.legend.model.SetBody.Written) line;
                if (written.local()) {
                    properties.put(line.property(), c.t.synthRecordField(written.value(), env));
                    continue;
                }
                value = expr(written.value(), env, c);
                prop = declared(set, line, c);
            }
            c.t.fits("property", new ExprType(prop.type(), prop.multiplicity()), value.info());
            properties.put(line.property(), value);
        }
        ExprType one = new ExprType(new Type.ClassType(set.classFqn()), ONE);
        TypedNewInstance made = new TypedNewInstance(set.classFqn(), properties, one, Evaluation.of(origin));
        TypedLambda mapper = new TypedLambda(List.of("row"), List.of(made), lambdaInfo(List.of(rows), one));
        return new TypedMap(source, mapper, new ExprType(one.type(), Multiplicity.Bounded.ZERO_MANY));
    }

    String why = "";

    /** {@code fn} read as rows mapped to one construction, or null. */
    static Plain plain(TypedFunction fn) {
        List<ValueSpecification> body = fn.body().orElse(null);
        if (body == null || body.size() != 1 || !(body.get(0) instanceof AppliedFunction mapped)
                || mapped.parameters().size() != 2
                || !(mapped.parameters().get(1) instanceof LambdaFunction mapper) || mapper.body().size() != 1
                || mapper.parameters().size() != 1
                || !(mapper.body().get(0) instanceof AppliedFunction construction)
                || construction.parameters().size() != 2
                || !(construction.parameters().get(0) instanceof PackageableElementPtr)
                || !(construction.parameters().get(1) instanceof NewInstance made)) {
            return null;
        }
        List<Line> lines = new ArrayList<>();
        for (NewInstance.KeyBinding kb : made.properties()) {
            if (kb.expression().isAdd()) return null;
            lines.add(new Line(kb.key(), kb.expression().value(), kb.expression().isLocal()));
        }
        return new Plain(fn, mapped.parameters().get(0), made.className(), made, lines, mapper.parameters().get(0).name());
    }

    static TypedSpec build(Plain p, C c) {
        Env scope = c.scope;
        TypedSpec source = rows(p.rows, scope, c);
        Type.RelationType rows = Type.relationSchema(source.info().type());
        if (rows == null) {
            throw new IllegalStateException("rows of no relation: " + source.info().type().getClass().getSimpleName());
        }
        ExprType rowType = new ExprType(rows, ONE);
        Env env = scope.with(p.row, rowType);
        Map<String, TypedSpec> properties = new LinkedHashMap<>();
        for (Line line : p.lines) {
            if (line.local) {
                TypedSpec value = c.t.synthRecordField(line.written, env);
                properties.put(line.key, value);
                continue;
            }
            TypedSpec value = expr(line.written, env, c);
            Property prop = c.ctx.findProperty(p.classFqn, line.key).orElseThrow(
                    () -> new IllegalStateException("no declared property (a generated or AllVersions one)"));
            c.t.fits("property", new ExprType(prop.type(), prop.multiplicity()), value.info());
            if (properties.put(line.key, value) != null) throw new IllegalStateException("two lines for one property");
        }
        ExprType one = new ExprType(new Type.ClassType(p.classFqn), ONE);
        TypedNewInstance made = new TypedNewInstance(p.classFqn, properties, one, Evaluation.of(p.made));
        TypedLambda mapper = new TypedLambda(List.of(p.row), List.of(made), lambdaInfo(List.of(rows), one));
        return new TypedMap(source, mapper, new ExprType(one.type(), Multiplicity.Bounded.ZERO_MANY));
    }

    static Property declared(com.legend.model.SetBody set, com.legend.model.SetBody.Line line, C c) {
        return c.ctx.findProperty(set.classFqn(), line.property()).orElseThrow(
                () -> new IllegalStateException("no declared property (a generated or AllVersions one)"));
    }

    static ExprType lambdaInfo(List<Type> params, ExprType result) {
        List<Type.Param> ps = new ArrayList<>();
        for (Type p : params) ps.add(new Type.Param(p, ONE));
        return new ExprType(PlatformTypes.lambdaType(new Type.FunctionType(ps, new Type.Param(result.type(), result.multiplicity()))), ONE);
    }

    static String shortName(String f) {
        return f.substring(f.lastIndexOf(':') + 1);
    }

    // ---- rows

    static final boolean SHARE = !"false".equals(System.getProperty("legend.spike.share"));

    /** The rows a set maps. Its joins, the rows under its own filter, are typed once for every set that writes
     *  them the same, and each other set takes them with identities of its own. */
    static TypedSpec rows(ValueSpecification v, Env scope, C c) {
        if (!SHARE || c.inJoins || !(v instanceof AppliedFunction af) || af.function().equals("tableReference")
                || af.function().equals("filter")) {
            return rowsHere(v, scope, c);
        }
        TypedSpec known = c.joins.get(v);
        if (known != null) {
            return ExtendedSet.own(known);
        }
        TypedSpec typed;
        c.inJoins = true;
        try {
            typed = rowsHere(v, scope, c);
        } finally {
            c.inJoins = false;
        }
        if (c.met != null && c.met.isEmpty()
                && !typed.anyNode(node -> node instanceof com.legend.compiler.spec.typed.TypedRefusal)) {
            c.joins.put(v, typed);
        }
        return typed;
    }

    static TypedSpec rowsHere(ValueSpecification v, Env scope, C c) {
        if (v instanceof AppliedFunction af) {
            String f = af.function();
            int n = af.parameters().size();
            if (f.equals("tableReference") && n == 2 && af.parameters().get(0) instanceof PackageableElementPtr db
                    && af.parameters().get(1) instanceof CString name) {
                TypedTableReference ref = c.tables.computeIfAbsent(db.fullPath() + "\u0000" + name.value(),
                        k -> (TypedTableReference) TableReferenceChecker.check(c.t, af, Env.empty()));
                return ref;
            }
            if (f.equals("filter") && n == 2 && af.parameters().get(1) instanceof LambdaFunction lam
                    && lam.parameters().size() == 1 && lam.body().size() == 1) {
                return filter(rows(af.parameters().get(0), scope, c), lam, scope, c);
            }
            if (f.equals(Pure.Lite.LEGACY_NAVIGATE)) {
                if (n == 3 && af.parameters().get(1) instanceof ColSpec cs && cs.function1() != null
                        && cs.function1().parameters().isEmpty() && af.parameters().get(2) instanceof PureCollection list
                        && !list.values().isEmpty()) {
                    return routes(af, cs, list, scope, c);
                }
                if ((n == 4 || n == 5) && af.parameters().get(1) instanceof ColSpec cs && cs.function1() != null
                        && cs.function1().parameters().isEmpty() && af.parameters().get(3) instanceof LambdaFunction condLam
                        && condLam.parameters().size() == 2 && condLam.body().size() == 1
                        && (n == 4 || af.parameters().get(4) instanceof CString)) {
                    return navigate(af, cs, condLam, scope, c);
                }
            }
            TypedSpec typed = c.t.synth(v, scope);
            return typed;
        }
        TypedSpec typed = c.t.synth(v, scope);
        return typed;
    }

    /** The class extent a navigate's slot is of, typed once a class. */
    static TypedSpec filter(TypedSpec src, LambdaFunction lam, Env scope, C c) {
        if (lam.parameters().size() != 1 || lam.body().size() != 1) {
            throw new IllegalStateException("a filter of no one-row condition");
        }
        Type.RelationType row = Type.relationSchema(src.info().type());
        if (row == null) throw new IllegalStateException("a filter over no relation");
        String name = lam.parameters().get(0).name();
        TypedSpec cond = expr(lam.body().get(0), scope.with(name, new ExprType(row, ONE)), c);
        if (!cond.info().equals(BOOL)) throw new IllegalStateException("a filter's condition of type " + cond.info());
        TypedLambda pred = new TypedLambda(List.of(name), List.of(cond), lambdaInfo(List.of(row), BOOL));
        return new TypedFilter(src, pred, new ExprType(new Type.GenericType(PlatformTypes.RELATION, List.of(row), List.of()), ONE),
                TypedFilter.Stamp.NONE);
    }

    static TypedSpec extent(ColSpec cs, C c) {
        ValueSpecification body = cs.function1().body().get(0);
        if (cs.function1().body().size() == 1 && body instanceof AppliedFunction all && all.parameters().size() == 1
                && all.parameters().get(0) instanceof PackageableElementPtr cls
                && all.function().equals("meta::pure::functions::collection::getAll")) {
            TypedSpec e = c.extents.computeIfAbsent(cls.fullPath(), k -> c.t.synth(body, Env.empty()));
            return e;
        }
        TypedSpec typed = c.t.synth(body, Env.empty());
        return typed;
    }

    static String schemaVar(TypedFunction sig) {
        Type.GenericType g = (Type.GenericType) sig.parameters().get(1).type();
        return ((Type.TypeVar) g.arguments().get(1)).name();
    }

    static TypedSpec navigate(AppliedFunction af, ColSpec cs, LambdaFunction condLam, Env env, C c) {
        return navigate(rows(af.parameters().get(0), env, c), cs, af.parameters().get(2), condLam,
                af.parameters().size() == 5 ? ((CString) af.parameters().get(4)).value() : null, env, c);
    }

    static TypedSpec navigate(TypedSpec source, ColSpec cs, ValueSpecification targetRows, LambdaFunction condLam,
            @com.legend.base.Nullable String setId, Env env, C c) {
        if (cs.function1() == null || !cs.function1().parameters().isEmpty() || condLam.parameters().size() != 2
                || condLam.body().size() != 1) {
            throw new IllegalStateException("a navigate of no slot and two-row condition");
        }
        TypedFunction sig = setId == null ? c.nav4 : c.nav5;
        Bindings b = new Bindings();
        c.t.kernel().unify(sig.parameters().get(0).type(), source.info().type(), b);
        c.t.kernel().unifyMult(sig.parameters().get(0).multiplicity(), source.info().multiplicity(), source.info().type(), b);
        TypedSpec ext = extent(cs, c);
        Type target = ext.info().type();
        if (!(target instanceof Type.ClassType)) throw new IllegalStateException("a slot of no class");
        TypedSpec tgtRows = rows(targetRows, env, c);
        c.t.kernel().unify(sig.parameters().get(2).type(), tgtRows.info().type(), b);
        c.t.kernel().unifyMult(sig.parameters().get(2).multiplicity(), tgtRows.info().multiplicity(), tgtRows.info().type(), b);
        b.bindType(schemaVar(sig), new Type.RelationType(List.of(new Type.Column(cs.name(), target, ONE))));
        Type.RelationType sRow = Type.requireRelationSchema(source.info().type());
        Type.RelationType tRow = Type.requireRelationSchema(tgtRows.info().type());
        String s = condLam.parameters().get(0).name(), t = condLam.parameters().get(1).name();
        TypedSpec cond = expr(condLam.body().get(0), env.with(s, new ExprType(sRow, ONE)).with(t, new ExprType(tRow, ONE)), c);
        if (!cond.info().equals(BOOL)) throw new IllegalStateException("a navigate's condition of type " + cond.info());
        TypedLambda pred = new TypedLambda(List.of(s, t), List.of(cond), lambdaInfo(List.of(sRow, tRow), BOOL));
        ExprType out = c.t.kernel().resolveOutput(sig.returnType(), sig.returnMultiplicity(), b);
        TypedSpec extent = ext instanceof TypedGetAll all
                ? all.ofSet(setId != null ? setId : SetId.defaultFor(all.classFqn())) : ext;
        return new TypedNavigate(source, Optional.of(cs.name()), extent, pred, Optional.empty(), cs.alias(),
                TypedNavigate.Form.PRE_MAP, out);
    }

    record TypedRoute(TypedSpec target, TypedSpec rows, TypedLambda cond, List<String> reads, Type.RelationType row, TypedSpec shape) { }

    static TypedSpec routes(AppliedFunction af, ColSpec cs, PureCollection list, Env env, C c) {
        TypedFunction sig = c.nav3;
        Bindings b = new Bindings();
        TypedSpec source = rows(af.parameters().get(0), env, c);
        c.t.kernel().unify(sig.parameters().get(0).type(), source.info().type(), b);
        c.t.kernel().unifyMult(sig.parameters().get(0).multiplicity(), source.info().multiplicity(), source.info().type(), b);
        Type.RelationType srcRow = Type.requireRelationSchema(source.info().type());
        TypedSpec ext = extent(cs, c);
        Type target = ext.info().type();
        if (!(target instanceof Type.ClassType)) throw new IllegalStateException("a slot of no class");
        List<TypedRoute> typed = new ArrayList<>();
        for (ValueSpecification v : list.values()) {
            if (!(v instanceof AppliedFunction r) || !Pure.Lite.ROUTE.equals(r.function()) || r.parameters().size() != 3
                    || !(r.parameters().get(2) instanceof LambdaFunction condLam) || condLam.parameters().size() != 2
                    || condLam.body().size() != 1) {
                throw new IllegalStateException("a route of another shape");
            }
            Bindings rb = new Bindings();
            c.t.kernel().unify(sig.parameters().get(0).type(), source.info().type(), rb);
            TypedSpec rTarget = setCall(r.parameters().get(0), env, c);
            if (!(Type.asClassType(rTarget.info().type()) instanceof Type.ClassType)) throw new IllegalStateException("a route to no class");
            TypedSpec rRows = rows(r.parameters().get(1), env, c);
            c.t.kernel().unify(c.route.parameters().get(1).type(), rRows.info().type(), rb);
            Type.RelationType row = Type.requireRelationSchema(rRows.info().type());
            String s = condLam.parameters().get(0).name(), t = condLam.parameters().get(1).name();
            TypedSpec body = expr(condLam.body().get(0), env.with(s, new ExprType(srcRow, ONE)).with(t, new ExprType(row, ONE)), c);
            if (!body.info().equals(BOOL)) throw new IllegalStateException("a route's condition of type " + body.info());
            TypedLambda cond = new TypedLambda(List.of(s, t), List.of(body), lambdaInfo(List.of(srcRow, row), BOOL));
            List<String> reads = new ArrayList<>();
            collectReads(body, t, reads);
            TypedSpec shape = eraseReads(body, t, s);
            typed.add(new TypedRoute(rTarget, rRows, cond, reads, row, shape));
        }
        List<TypedSpec> shapes = new ArrayList<>();
        List<Type.Column> keyCols = new ArrayList<>();
        List<TypedNavigate.Route> routes = new ArrayList<>();
        for (TypedRoute r : typed) {
            int g = shapes.indexOf(r.shape());
            if (g < 0) {
                shapes.add(r.shape());
                g = shapes.size() - 1;
                for (int k = 0; k < r.reads().size(); k++) {
                    keyCols.add(new Type.Column(keyName(g, k), columnType(r.row(), r.reads().get(k)), Multiplicity.Bounded.ZERO_ONE));
                }
            }
            List<String> names = new ArrayList<>();
            for (int k = 0; k < r.reads().size(); k++) names.add(keyName(g, k));
            routes.add(new TypedNavigate.Route(r.target(), r.rows(), r.cond(), r.reads(), names));
        }
        Type.RelationType urow = new Type.RelationType(keyCols);
        String sParam = typed.get(0).cond().parameters().get(0);
        ExprType uInfo = new ExprType(urow, ONE);
        TypedSpec or = null;
        List<TypedSpec> done = new ArrayList<>();
        for (int i = 0; i < typed.size(); i++) {
            TypedRoute r = typed.get(i);
            if (done.contains(r.shape())) continue;
            done.add(r.shape());
            TypedSpec body = r.cond().body().get(0);
            TypedSpec re = repointReads(body, r.cond().parameters().get(1), "u", uInfo, r.reads(), routes.get(i).keyNames(), urow);
            re = renameVar(re, r.cond().parameters().get(0), sParam, new ExprType(srcRow, ONE));
            or = or == null ? re : new TypedNativeCall(c.or, List.of(or, re), BOOL, null);
        }
        TypedLambda pred = new TypedLambda(List.of(sParam, "u"), List.of(Objects.requireNonNull(or)),
                new ExprType(new Type.FunctionType(List.of(new Type.Param(srcRow, ONE), new Type.Param(urow, ONE)),
                        new Type.Param(Type.Primitive.BOOLEAN, ONE)), ONE));
        b.bindType(schemaVar(sig), new Type.RelationType(List.of(new Type.Column(cs.name(), target, ONE))));
        ExprType out = c.t.kernel().resolveOutput(sig.returnType(), sig.returnMultiplicity(), b);
        return new TypedNavigate(source, Optional.of(cs.name()), ext, pred, Optional.empty(), cs.alias(),
                TypedNavigate.Form.PRE_MAP, out, routes);
    }

    /** A route's target: a call of a set's function, typed from the written code (its identity is the written call). */
    static TypedSpec setCall(ValueSpecification v, Env env, C c) {
        TypedSpec typed = c.t.synth(v, env);
        return typed;
    }

    static String keyName(int shape, int k) {
        return "__route" + shape + "_" + k;
    }

    static Type columnType(Type.RelationType row, String path) {
        Type.RelationType at = row;
        String[] parts = path.split("\\.");
        Type found = null;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            Type.Column col = at.columns().stream().filter(x -> x.name().equals(part)).findFirst().orElseThrow();
            found = col.type();
            if (i + 1 < parts.length) {
                at = col.type() instanceof Type.RelationType bare ? bare : Objects.requireNonNull(Type.relationSchema(col.type()));
            }
        }
        return Objects.requireNonNull(found);
    }

    static String readPath(TypedSpec n, String var) {
        if (n instanceof TypedPropertyAccess pa) {
            if (pa.source() instanceof TypedVariable v && v.name().equals(var)) return pa.property();
            if (pa.source() instanceof TypedPropertyAccess inner && inner.source() instanceof TypedVariable v2 && v2.name().equals(var)) {
                return inner.property() + "." + pa.property();
            }
        }
        return null;
    }

    static void collectReads(TypedSpec n, String var, List<String> out) {
        String path = readPath(n, var);
        if (path != null) {
            if (!out.contains(path)) out.add(path);
            return;
        }
        for (TypedSpec k : n.children()) collectReads(k, var, out);
    }

    static TypedSpec eraseReads(TypedSpec n, String tVar, String sVar) {
        if (readPath(n, tVar) != null && n instanceof TypedPropertyAccess pa) {
            return new TypedPropertyAccess(new TypedVariable("?", pa.info()), "?", pa.info());
        }
        String sp = readPath(n, sVar);
        if (sp != null && n instanceof TypedPropertyAccess pa) {
            return new TypedPropertyAccess(new TypedVariable("s", pa.info()), sp, pa.info());
        }
        List<TypedSpec> kids = n.children();
        if (kids.isEmpty()) return n;
        List<TypedSpec> erased = kids.stream().map(k -> eraseReads(k, tVar, sVar)).toList();
        if (n instanceof TypedNativeCall nc) return nc.with(erased, nc.info(), null);
        return n.withChildren(erased);
    }

    static TypedSpec repointReads(TypedSpec n, String tVar, String uVar, ExprType uInfo, List<String> reads, List<String> keys,
            Type.RelationType urow) {
        String path = readPath(n, tVar);
        if (path != null) {
            String key = keys.get(reads.indexOf(path));
            Type kt = urow.columns().stream().filter(x -> x.name().equals(key)).findFirst().orElseThrow().type();
            return new TypedPropertyAccess(new TypedVariable(uVar, uInfo), key, new ExprType(kt, Multiplicity.Bounded.ZERO_ONE));
        }
        List<TypedSpec> kids = n.children();
        if (kids.isEmpty()) return n;
        return n.withChildren(kids.stream().map(k -> repointReads(k, tVar, uVar, uInfo, reads, keys, urow)).toList());
    }

    static TypedSpec renameVar(TypedSpec n, String from, String to, ExprType info) {
        if (from.equals(to)) return n;
        if (n instanceof TypedVariable v && v.name().equals(from)) return new TypedVariable(to, info);
        List<TypedSpec> kids = n.children();
        if (kids.isEmpty()) return n;
        return n.withChildren(kids.stream().map(k -> renameVar(k, from, to, info)).toList());
    }

    // ---- expressions

    static TypedSpec byTyper(ValueSpecification v, Env env, C c, String kind) {
        if (SpecCompiler.SHADOW) {
            SpecCompiler.count("by the type-checker: " + kind);
        }
        return c.t.synth(v, env);
    }

    static TypedSpec expr(ValueSpecification v, Env env, C c) {
        if (v instanceof Variable var) {
            ExprType type = env.lookup(var.name()).orElse(null);
            if (type == null) return byTyper(v, env, c, "a variable not in scope");
            return new TypedVariable(var.name(), type);
        }
        if (v instanceof CString s) {
            return new TypedCString(s.value(), ExprType.one(Type.Primitive.STRING));
        }
        if (v instanceof CInteger i) {
            return new TypedCInteger(i.value(), ExprType.one(Type.Primitive.INTEGER));
        }
        if (v instanceof CBoolean b) {
            return new TypedCBoolean(b.value(), ExprType.one(Type.Primitive.BOOLEAN));
        }
        if (v instanceof com.legend.protocol.spec.EnumValue ev) {
            var en = c.ctx.findEnum(ev.fullPath()).orElse(null);
            if (en != null && en.values().contains(ev.value())) {
                return new com.legend.compiler.spec.typed.TypedEnumValue(ev.fullPath(), ev.value(), ExprType.one(new Type.EnumType(ev.fullPath())));
            }
            return byTyper(v, env, c, "an enum value of no enumeration");
        }
        if (v instanceof AppliedProperty ap) {
            TypedSpec read = read(ap, env, c);
            return read != null ? read : byTyper(v, env, c, "a read that is no column's");
        }
        if (v instanceof AppliedFunction af) {
            String f = af.function();
            int n = af.parameters().size();
            if (f.equals(Pure.Lite.TRUST_ONE) && n == 1) {
                TypedSpec x = expr(af.parameters().get(0), env, c);
                return new TypedNativeCall(c.trustOne, List.of(x), new ExprType(x.info().type(), ONE), null);
            }
            if (f.equals(EQUAL) && n == 2) {
                List<TypedSpec> args = List.of(expr(af.parameters().get(0), env, c), expr(af.parameters().get(1), env, c));
                TypedSpec call = CallNodes.mint(c.ctx.implementations(), c.equal, args, BOOL, null);
                return c.t.compared(call, c.equal, args, null);
            }
            if (f.equals("and")) f = AND;
            if (f.equals("or")) f = OR;
            if (f.equals(IF) && n == 3 && af.parameters().get(1) instanceof LambdaFunction th && th.parameters().isEmpty()
                    && th.body().size() == 1 && af.parameters().get(2) instanceof LambdaFunction el && el.parameters().isEmpty()
                    && el.body().size() == 1) {
                TypedSpec cond = expr(af.parameters().get(0), env, c);
                if (cond.info().equals(BOOL)) {
                    TypedSpec a = expr(th.body().get(0), env, c), b = expr(el.body().get(0), env, c);
                    return new TypedIf(cond, a, Optional.of(b), new ExprType(c.t.kernel().commonSupertype(a.info().type(), b.info().type()),
                            Multiplicity.union(a.info().multiplicity(), b.info().multiplicity())));
                }
                return byTyper(v, env, c, "a call: if of no Boolean[1]");
            }
            if (f.equals(Pure.Lite.TYPE_AS_DECLARED) && n == 2) {
                TypedSpec x = expr(af.parameters().get(0), env, c);
                if (c.t.synth(af.parameters().get(1), env) instanceof com.legend.compiler.spec.typed.TypedTypeRef tr) {
                    return new TypedNativeCall(c.typeAs, List.of(x), new ExprType(tr.target(), x.info().multiplicity()));
                }
                return byTyper(v, env, c, "a call: typeAsDeclared of no type");
            }
            if ((f.equals(AND) || f.equals(OR)) && n == 2) {
                TypedSpec a = expr(af.parameters().get(0), env, c), b = expr(af.parameters().get(1), env, c);
                if (a.info().equals(BOOL) && b.info().equals(BOOL)) {
                    return CallNodes.mint(c.ctx.implementations(), f.equals(AND) ? c.and : c.or, List.of(a, b), BOOL, null);
                }
                return byTyper(v, env, c, "a call: and, or of no two Boolean[1]");
            }
            if (f.equals(NOT) && n == 1) {
                TypedSpec a = expr(af.parameters().get(0), env, c);
                if (a.info().equals(BOOL)) {
                    return CallNodes.mint(c.ctx.implementations(), c.not, List.of(a), BOOL, null);
                }
                return byTyper(v, env, c, "a call: not of no Boolean[1]");
            }
            return byTyper(v, env, c, "a call: " + shortName(f));
        }
        return byTyper(v, env, c, v.getClass().getSimpleName());
    }

    /** {@code v} read as a row in scope or a column of one (a joined sub-row's among them), or null where it is neither. */
    static TypedSpec read(ValueSpecification v, Env env, C c) {
        if (v instanceof Variable var) {
            ExprType t = env.lookup(var.name()).orElse(null);
            return t != null ? new TypedVariable(var.name(), t) : null;
        }
        if (v instanceof AppliedProperty ap) {
            TypedSpec src = read(ap.receiver(), env, c);
            if (src == null || !src.info().multiplicity().equals(ONE) || !(src.info().type() instanceof Type.RelationType rel)) {
                return null;
            }
            Type.Column col = c.column(rel, ap.property());
            return col == null ? null : new TypedPropertyAccess(src, ap.property(), new ExprType(col.type(), col.multiplicity()));
        }
        return null;
    }
}
