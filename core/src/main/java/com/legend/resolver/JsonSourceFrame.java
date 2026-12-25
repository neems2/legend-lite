// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.Property;
import com.legend.compiler.element.TypedClass;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedCollectionRelation;
import com.legend.compiler.spec.typed.TypedCString;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNavigate;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSourceUrl;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.error.NotImplementedException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * THE JSON SOURCE FRAME (XStore leg §1, re-platformed by JAVA_EVICTION_PLAN
 * E3; onto the load by B2a, 2026-11-11, docs/DATA_DELIVERY_DESIGN_2026_11_10.md
 * §5): a {@code JsonModelConnection(class=C, url='data:application/json,…')}
 * realizes as the payload's {@code data:} source relation -- one row per
 * record holding its raw JSON text and its place ({@link TypedSourceUrl#ORDINAL});
 * the planner cuts the payload into its records and its database's dialect
 * reads them in the statement itself, one bound parameter or its own rows
 * ({@code planner.DataSources}; the JSON pass, 2026-11-11). The DATABASE does all
 * reading (every property binds as a typed variant extraction over the
 * {@code data} cell: registered {@code get} + the {@code to(@T)} cast +
 * {@code toOne}). The CLASS DECLARATION is the schema (model-driven DDL
 * discipline). An object, or a list of them, that a record holds under a
 * class-typed property is a frame of its own, one row an object ({@link #held}),
 * and the property a step to it as a mapping's join is, so whatever reads a join
 * reads it.
 */
final class JsonSourceFrame {

    /** The hidden row-identity column (never a binding). */
    static final String FRAME_ORDINAL = com.legend.compiler.spec.typed.TypedSourceUrl.ORDINAL;

    private JsonSourceFrame() {
    }

    /** {@code ${var}} URL-template substitution from the let env (the
     * engine binds url parameters from in-scope query lets); a var whose
     * let is not a string LITERAL stays verbatim — its row is textual and
     * downstream filters treat it as data (loud divergence, never crash). */
    static Map<String, String> substituteUrlParams(Map<String, String> urls,
            Map<String, TypedSpec> letBindings) {
        Map<String, String> out = new LinkedHashMap<>();
        for (var e : urls.entrySet()) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\\$\\{(\\w+)\\}").matcher(e.getValue());
            // StringBuffer, not StringBuilder: the StringBuilder overloads
            // of Matcher.appendReplacement/appendTail are Java 9 additions
            // that TeaVM's class library does not carry, and the planner
            // has to survive an ahead-of-time compile to WebAssembly. The
            // synchronisation costs nothing on a local that never escapes.
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                TypedSpec b = letBindings.get(m.group(1));
                m.appendReplacement(sb,
                        java.util.regex.Matcher.quoteReplacement(
                                b instanceof TypedCString cs
                                        ? cs.value() : m.group(0)));
            }
            m.appendTail(sb);
            out.put(e.getKey(), sb.toString());
        }
        return out;
    }

    /** Whether a frame reads {@code url}: a document written in it. */
    static boolean reads(String url) {
        return url.startsWith("data:application/json,");
    }

    /** {@code classFqn}'s frame over the JSON connection's {@code url}: the
     *  payload's {@code data:} source relation, each class property a typed
     *  read of a record's {@code data} cell. */
    static ClassSource frame(ModelContext ctx, String mappingFqn,
            String classFqn, String url, StoreResolver.Context context) {
        if (!reads(url)) {
            throw new NotImplementedException("JsonModelConnection url for '"
                    + classFqn + "' is not a data:application/json literal —"
                    + " remote/parameterized sources are not supported yet");
        }
        var cls = ctx.findClass(classFqn).orElseThrow(() ->
                new IllegalStateException("resolver bug: JSON-sourced class '"
                        + classFqn + "' unknown to the model"));
        Type variant = new Type.ClassType(
                com.legend.compiler.element.type.PlatformTypes.VARIANT);
        var one = Multiplicity.Bounded.ONE;
        // one row per record: its RAW TEXT, a Variant cell the database parses,
        // and the HIDDEN ROW ORDINAL, its place in the payload: two sets
        // composed over the SAME frame read one table and correlate on it
        // (mixed-union per-member children, XSTORE_LEG design). Not a class
        // property: excluded from bindings, so no serialize leaf or query
        // read ever sees it. The payload's records are the planner's cut
        // (DataSources), loaded by the plan: never rows in the statement.
        Type.RelationType rowType = new Type.RelationType(List.of(
                new Type.Column("data", variant, one),
                new Type.Column(FRAME_ORDINAL, Type.Primitive.INTEGER, one)));
        return source(ctx, mappingFqn, cls, SET_ID,
                new TypedSourceUrl(url, new ExprType(Type.relation(rowType), one), true), rowType, context);
    }

    private static final String SET_ID = "json";
    /** The column of an object's place among those its record holds under the property, named by the way to it. */
    private static final String HELD_PLACE = "u_frame_at";
    private static final String HELD = "u_frame_held__";

    /** Whether {@code column} is one of those that say which record, and which object of it, a frame's row is. */
    static boolean isKey(String column) {
        return column.equals(FRAME_ORDINAL) || column.startsWith(HELD_PLACE);
    }

    /** The place of the objects held under {@code property} by the rows whose keys are {@code keys}. */
    private static Type.Column place(List<Type.Column> keys, String property) {
        String of = keys.get(keys.size() - 1).name();
        return new Type.Column((of.equals(FRAME_ORDINAL) ? HELD_PLACE : of) + "_" + property, Type.Primitive.INTEGER,
                Multiplicity.Bounded.ONE);
    }

    /** The columns of {@code rows} that say where its objects stand in their lists: a frame's keys, under whatever
     *  prefix a join gave them, each once. None where the rows start at a table, whose order is its own. */
    static List<Type.Column> places(TypedSpec rows) {
        TypedSpec from = rows;
        while (!from.children().isEmpty()) {
            from = from.children().get(0);
        }
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        return from instanceof TypedSourceUrl json && json.records()
                || row.columns().stream().anyMatch(c -> c.name().equals(FRAME_ORDINAL)) ? places(row) : List.of();
    }

    static List<Type.Column> places(Type.RelationType row) {
        Map<String, Type.Column> out = new LinkedHashMap<>();
        for (Type.Column c : row.columns()) {
            int at = Math.max(c.name().indexOf(FRAME_ORDINAL), c.name().indexOf(HELD_PLACE));
            if (at >= 0) {
                out.putIfAbsent(c.name().substring(at), c);
            }
        }
        return List.copyOf(out.values());
    }

    /** The id the step of the frame {@code setId} of {@code classFqn} to the objects held under {@code property} goes to:
     *  no mapping can write it. */
    static String heldId(@com.legend.base.Nullable String setId, String classFqn, String property) {
        return setId + "\u0000" + classFqn + "." + property;
    }

    /** The properties of {@code classFqn} whose values are objects a record holds, each reached as a navigation: its
     *  own, those it inherits, and those an association gives it that {@code mappingFqn} does not map otherwise. */
    static Map<String, Type.ClassType> objects(ModelContext ctx, String mappingFqn, String classFqn) {
        Map<String, Type.ClassType> out = new LinkedHashMap<>();
        if (classFqn.equals(PlatformTypes.ANY)) {
            return out;   // a plain value
        }
        for (Property p : properties(ctx, mappingFqn, classFqn)) {
            if (Type.asClassType(p.type()) instanceof Type.ClassType ct && !PlatformTypes.isVariant(ct)
                    && ctx.findClass(ct.fqn()).isPresent()) {
                out.put(p.name(), ct);
            } else if (p.multiplicity().isMany()) {
                out.put(EACH + p.name(), new Type.ClassType(PlatformTypes.ANY));
            }
        }
        return out;
    }

    private static List<Property> properties(ModelContext ctx, String mappingFqn, String classFqn) {
        Map<String, Property> out = new LinkedHashMap<>();
        collect(ctx, mappingFqn, classFqn, out);
        // an object may be of a subclass, whose properties its record then holds
        for (String sub : ctx.subtree(classFqn)) {
            Map<String, Property> its = new LinkedHashMap<>();
            collect(ctx, mappingFqn, sub, its);
            its.forEach((name, q) -> out.putIfAbsent(name, new Property.Stored(name, q.type(), q.multiplicity().isMany()
                    ? Multiplicity.Bounded.ZERO_MANY : Multiplicity.Bounded.ZERO_ONE)));
        }
        return List.copyOf(out.values());
    }

    /** What the property of a frame's object that is one of its keys starts with. */
    static final String KEY = "u_key_";

    /** The properties that say which object of its frame one is. */
    static List<Type.Column> keysOf(ClassSource frame) {
        return keys(frame.rowType());
    }

    /** What the property of an object that reaches each value of a plain list it holds, a row a value, starts with. */
    static final String EACH = "u_each_";
    /** The value such a row holds. */
    static final String VALUE = "u_value";

    private static final String OF = "u_of_";

    /** The name an object of {@code classFqn} is asked {@code property} by: the property's own, but where classes of
     *  its family declare it otherwise, the name of its declaring class's. */
    static String asked(ModelContext ctx, String classFqn, String property) {
        java.util.Set<String> up = new java.util.LinkedHashSet<>();
        up(ctx, classFqn, up);
        java.util.Set<String> family = new java.util.LinkedHashSet<>(up);
        up.forEach(c -> family.addAll(ctx.subtree(c)));
        java.util.Set<List<Object>> ways = new java.util.HashSet<>();
        for (String c : family) {
            own(ctx, c, property).ifPresent(q -> ways.add(List.of(q.type(), q.multiplicity().isMany())));
        }
        return ways.size() < 2 ? property : up.stream().filter(c -> own(ctx, c, property).isPresent()).findFirst()
                .map(c -> OF + c.replace("::", "_") + "$$" + property).orElse(property);
    }

    private static void up(ModelContext ctx, String classFqn, java.util.Set<String> out) {
        TypedClass cls = ctx.findClass(classFqn).orElseThrow();
        if (!cls.isNative() && out.add(classFqn)) {
            cls.superClassFqns().forEach(s -> up(ctx, s, out));
        }
    }

    private static Optional<Property> own(ModelContext ctx, String classFqn, String property) {
        return ctx.findClass(classFqn).orElseThrow().properties().stream().filter(q -> q instanceof Property.Stored
                && q.name().equals(property)).findFirst();
    }

    /** The key a record holds the property asked by {@code name} under. */
    private static String key(String name) {
        return name.startsWith(OF) ? name.substring(name.indexOf("$$") + 2) : name;
    }

    private static void collect(ModelContext ctx, String mappingFqn, String classFqn, Map<String, Property> out) {
        TypedClass cls = ctx.findClass(classFqn).orElseThrow();
        for (Property p : cls.properties()) {
            if (p instanceof Property.Stored s) {
                String name = asked(ctx, classFqn, p.name());
                out.putIfAbsent(name, name.equals(p.name()) ? p : new Property.Stored(name, s.type(), s.multiplicity()));
            }
        }
        for (String name : ctx.associationProperties(classFqn)) {
            String of = ctx.findAssociationOf(classFqn, name).orElseThrow().qualifiedName();
            if (ctx.findMapping(mappingFqn).orElseThrow().withIncludes(ctx::findMapping).stream()
                    .allMatch(m -> m.associationBinding(of) == null)) {
                ctx.findProperty(classFqn, name).ifPresent(p -> out.putIfAbsent(name, p));
            }
        }
        cls.superClassFqns().stream().filter(s -> ctx.findClass(s).filter(c -> !c.isNative()).isPresent())
                .forEach(s -> collect(ctx, mappingFqn, s, out));
    }

    /** The frame of the objects {@code of}'s records hold under {@code property}, one row an object: its own JSON, its
     *  record's keys, and its place among them. */
    static ClassSource held(ModelContext ctx, ClassSource of, String property) {
        var one = Multiplicity.Bounded.ONE;
        Type variant = new Type.ClassType(PlatformTypes.VARIANT);
        boolean plain = property.startsWith(EACH);
        String name = plain ? property.substring(EACH.length()) : property;
        var p = properties(ctx, of.mappingFqn(), of.classFqn()).stream().filter(q -> q.name().equals(name))
                .findFirst().orElseThrow();
        TypedSpec records = records(of.pipeline());
        Type.RelationType record = Type.requireRelationSchema(records.info().type());
        List<Type.Column> keys = keys(record);
        Type.Column place = place(keys, property);
        Type.RelationType object = new Type.RelationType(List.of(new Type.Column(HELD, variant, one), place));

        TypedVariable r = new TypedVariable("r_record", ExprType.one(record));
        Type any = new Type.ClassType(PlatformTypes.ANY);
        TypedSpec objects = new TypedNativeCall(fn(ctx, com.legend.builtin.Pure.Lite.VALUES_IN, 3),
                List.of(get(ctx, column(r, "data", variant), key(name)), new TypedTypeRef(variant, ExprType.one(variant)),
                        new TypedTypeRef(any, new ExprType(any, p.multiplicity()))),
                new ExprType(variant, p.multiplicity()));
        List<Type.Column> both = new ArrayList<>(record.columns());
        both.addAll(object.columns());
        Type.RelationType beside = new Type.RelationType(both);
        TypedSpec rows = new TypedNativeCall(fn(ctx, "meta::pure::functions::relation::lateral", 2), List.of(records,
                lambda(List.of(r), new TypedCollectionRelation(objects, HELD, place.name(),
                        ExprType.one(Type.relation(object))))), ExprType.one(Type.relation(beside)));

        TypedVariable h = new TypedVariable("r_held", ExprType.one(beside));
        List<TypedFuncCol> columns = new ArrayList<>();
        List<Type.Column> own = new ArrayList<>();
        columns.add(new TypedFuncCol("data", lambda(List.of(h), column(h, HELD, variant)), null));
        own.add(new Type.Column("data", variant, one));
        for (Type.Column k : both) {
            if (isKey(k.name())) {
                columns.add(new TypedFuncCol(k.name(), lambda(List.of(h), column(h, k.name(), k.type())), null));
                own.add(k);
            }
        }
        Type.RelationType rowType = new Type.RelationType(own);
        if (plain) {
            TypedVariable v = new TypedVariable("src_json", ExprType.one(rowType));
            Map<String, TypedSpec> bindings = new LinkedHashMap<>();
            bindings.put(VALUE, new TypedCast(get(ctx, column(v, "data", variant), "$"), p.type(),
                    new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE), TypedCast.PURE_CAST));
            keys(rowType).forEach(k -> bindings.put(KEY + k.name(), column(v, k.name(), k.type())));
            return new ClassSource(of.mappingFqn(), PlatformTypes.ANY, heldId(of.setId(), of.classFqn(), property),
                    new TypedProject(rows, columns, ExprType.one(Type.relation(rowType))), "src_json", bindings, rowType,
                    false, of.context());
        }
        Type.ClassType cls = (Type.ClassType) Objects.requireNonNull(Type.asClassType(p.type()));
        return source(ctx, of.mappingFqn(), ctx.findClass(cls.fqn()).orElseThrow(),
                heldId(of.setId(), of.classFqn(), property),
                new TypedProject(rows, columns, ExprType.one(Type.relation(rowType))), rowType, of.context());
    }

    /** SPIKE: the frame of the object a table's column holds, one row a row of {@code rows} whose column holds one:
     *  the record is the column's value, its place the row's primary key. */
    static ClassSource ofColumn(ModelContext ctx, String mappingFqn, String classFqn, String setId, TypedSpec of,
            String rowVar, TypedSpec document, Type.Column key, StoreResolver.Context context) {
        TypedSpec rows = own(of);
        var one = Multiplicity.Bounded.ONE;
        Type variant = new Type.ClassType(PlatformTypes.VARIANT);
        Type.RelationType table = Type.requireRelationSchema(rows.info().type());
        TypedVariable r = new TypedVariable(rowVar, ExprType.one(table));
        TypedSpec there = new TypedFilter(rows, lambda(List.of(r), new TypedNativeCall(new Callees(ctx).isNotEmpty(),
                List.of(document.withInfo(new ExprType(variant, Multiplicity.Bounded.ZERO_ONE))),
                ExprType.one(Type.Primitive.BOOLEAN))), rows.info(), TypedFilter.Stamp.NONE);
        Type.RelationType rowType = new Type.RelationType(List.of(new Type.Column("data", variant, one),
                new Type.Column(FRAME_ORDINAL, key.type(), one)));
        TypedSpec held = new TypedProject(there, List.of(
                new TypedFuncCol("data", lambda(List.of(r), document.withInfo(ExprType.one(variant))), null),
                new TypedFuncCol(FRAME_ORDINAL, lambda(List.of(r), column(r, key.name(), key.type())), null)),
                ExprType.one(Type.relation(rowType)));
        return source(ctx, mappingFqn, ctx.findClass(classFqn).orElseThrow(), setId, held, rowType, context);
    }

    /** A set's own rows, without what it joins. */
    private static TypedSpec own(TypedSpec rows) {
        return switch (rows) {
            case TypedNavigate step -> own(step.source());
            case com.legend.compiler.spec.typed.TypedJoin j -> own(j.left());
            case TypedFilter f when own(f.source()) != f.source() -> own(f.source());
            default -> rows;
        };
    }

    /** SPIKE: {@code rows} with a step under {@code slot} to that frame. */
    static TypedNavigate stepToColumn(ModelContext ctx, TypedSpec rows, String slot, Type.ClassType cls, String setId,
            Type.Column key) {
        var one = Multiplicity.Bounded.ONE;
        Type.RelationType row = Type.requireRelationSchema(rows.info().type());
        List<Type.Column> columns = new ArrayList<>(row.columns());
        columns.add(new Type.Column(slot, cls, one));
        TypedVariable r = new TypedVariable("r_record", ExprType.one(row));
        TypedVariable h = new TypedVariable("r_held", ExprType.one(new Type.RelationType(List.of(
                new Type.Column("data", new Type.ClassType(PlatformTypes.VARIANT), one),
                new Type.Column(FRAME_ORDINAL, key.type(), one)))));
        return new TypedNavigate(rows, Optional.of(slot), new TypedGetAll(cls.fqn(), List.of(), false, false,
                new ExprType(cls, Multiplicity.Bounded.ZERO_MANY), setId), lambda(List.of(r, h),
                new TypedNativeCall(Objects.requireNonNull(new Callees(ctx).equal()), List.of(
                        column(r, key.name(), key.type()), column(h, FRAME_ORDINAL, key.type())),
                        ExprType.one(Type.Primitive.BOOLEAN))),
                TypedNavigate.Form.PRE_MAP, ExprType.one(Type.relation(new Type.RelationType(columns))));
    }

    /** A frame's rows, below its steps. */
    private static TypedSpec records(TypedSpec pipeline) {
        return pipeline instanceof TypedNavigate step ? records(step.source()) : pipeline;
    }

    private static List<Type.Column> keys(Type.RelationType row) {
        return row.columns().stream().filter(c -> isKey(c.name())).toList();
    }

    /** {@code cls} read of {@code rows}, each one's {@code data} its record's JSON: a plain property is a read of the
     *  cell, and one whose values are objects a step to their own frame, which finds its record by the record's keys. */
    private static ClassSource source(ModelContext ctx, String mappingFqn, TypedClass cls, String setId, TypedSpec rows,
            Type.RelationType rowType, StoreResolver.Context context) {
        var one = Multiplicity.Bounded.ONE;
        TypedSpec pipeline = rows;
        List<Type.Column> columns = new ArrayList<>(rowType.columns());
        Map<String, Type.Column> steps = new LinkedHashMap<>();
        for (var o : objects(ctx, mappingFqn, cls.qualifiedName()).entrySet()) {
            String slot = o.getKey();
            while (columns.stream().map(Type.Column::name).toList().contains(slot)) {
                slot += "_";
            }
            Type.Column step = new Type.Column(slot, o.getValue(), one);
            steps.put(o.getKey(), step);
            columns.add(step);
            List<Type.Column> keys = keys(rowType);
            List<Type.Column> held = new ArrayList<>(keys);
            held.add(0, new Type.Column("data", new Type.ClassType(PlatformTypes.VARIANT), one));
            held.add(place(keys, o.getKey()));
            TypedVariable r = new TypedVariable("r_record", ExprType.one(rowType));
            TypedVariable h = new TypedVariable("r_held", ExprType.one(new Type.RelationType(held)));
            Callees callees = new Callees(ctx);
            ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
            TypedSpec on = null;
            for (Type.Column k : keys) {
                TypedSpec same = new TypedNativeCall(Objects.requireNonNull(callees.equal()),
                        List.of(column(r, k.name(), k.type()), column(h, k.name(), k.type())), bool);
                on = on == null ? same : new TypedNativeCall(callees.and(), List.of(on, same), bool);
            }
            pipeline = new TypedNavigate(pipeline, Optional.of(slot), new TypedGetAll(o.getValue().fqn(), List.of(),
                    false, false, new ExprType(o.getValue(), Multiplicity.Bounded.ZERO_MANY),
                    heldId(setId, cls.qualifiedName(), o.getKey())), lambda(List.of(r, h), Objects.requireNonNull(on)),
                    TypedNavigate.Form.PRE_MAP, ExprType.one(Type.relation(new Type.RelationType(columns))));
        }
        Type.RelationType row = new Type.RelationType(columns);
        TypedVariable each = new TypedVariable("src_json", ExprType.one(row));
        Map<String, TypedSpec> bindings = plain(ctx, properties(ctx, mappingFqn, cls.qualifiedName()), each);
        steps.forEach((property, step) -> bindings.put(property, column(each, step.name(), step.type())));
        subclasses(ctx, cls.qualifiedName(), each, bindings);
        keys(rowType).forEach(k -> bindings.put(KEY + k.name(), column(each, k.name(), k.type())));
        if (rowType.columns().stream().anyMatch(c -> c.name().equals(FRAME_ORDINAL))) {
            // what a record says of itself: its place in the payload, from one, and its text
            ExprType whole = ExprType.one(Type.Primitive.INTEGER);
            bindings.put(com.legend.compiler.spec.typed.TypedSerializeGraph.RECORD_NUMBER, new TypedNativeCall(
                    fn(ctx, "meta::pure::functions::math::plus", Type.Primitive.INTEGER),
                    List.of(new com.legend.compiler.spec.typed.TypedCollection(List.of(
                            column(each, FRAME_ORDINAL, Type.Primitive.INTEGER),
                            new com.legend.compiler.spec.typed.TypedCInteger(1L, whole)),
                            new ExprType(Type.Primitive.INTEGER, Multiplicity.Bounded.ZERO_MANY))), whole));
            bindings.put(com.legend.compiler.spec.typed.TypedSerializeGraph.RECORD_TEXT, new TypedCast(
                    column(each, "data", new Type.ClassType(PlatformTypes.VARIANT)), Type.Primitive.STRING,
                    ExprType.one(Type.Primitive.STRING), TypedCast.PURE_CAST));
        }
        if (bindings.isEmpty()) {
            throw new NotImplementedException("JSON-sourced class '" + cls.qualifiedName()
                    + "' declares no properties — nothing to realize");
        }
        return new ClassSource(mappingFqn, cls.qualifiedName(), setId, pipeline, "src_json", bindings, row, false,
                context);
    }

    /** Whether an object of {@code classFqn} is one of each of its subclasses, which its {@code @type} says by path or
     *  by simple name: a value where it is, none where it is not. */
    private static void subclasses(ModelContext ctx, String classFqn, TypedVariable row,
            Map<String, TypedSpec> bindings) {
        ExprType text = ExprType.one(Type.Primitive.STRING);
        ExprType maybe = new ExprType(Type.Primitive.STRING, Multiplicity.Bounded.ZERO_ONE);
        for (String sub : ctx.subtree(classFqn)) {
            List<TypedSpec> names = new ArrayList<>();
            List<String> its = new ArrayList<>(ctx.subtree(sub));
            its.add(sub);
            for (String is : its) {
                names.add(new com.legend.compiler.spec.typed.TypedCString(is, text));
                names.add(new com.legend.compiler.spec.typed.TypedCString(is.substring(is.lastIndexOf(':') + 1), text));
            }
            TypedSpec said = new TypedCast(get(ctx, column(row, "data", new Type.ClassType(PlatformTypes.VARIANT)),
                    "@type"), Type.Primitive.STRING, maybe, TypedCast.PURE_CAST);
            TypedSpec is = new TypedNativeCall(ctx.findFunction("meta::pure::functions::collection::in").stream()
                    .filter(f -> f.parameters().size() == 2 && f.parameters().get(0).multiplicity()
                            .equals(Multiplicity.Bounded.ZERO_ONE)).findFirst().orElseThrow(),
                    List.of(said, new com.legend.compiler.spec.typed.TypedCollection(names,
                            new ExprType(Type.Primitive.STRING, Multiplicity.Bounded.ZERO_MANY))),
                    ExprType.one(Type.Primitive.BOOLEAN));
            bindings.put(isA(sub), new com.legend.compiler.spec.typed.TypedIf(is, said, Optional.empty(), maybe));
        }
    }

    /** The property that says whether an object is of the class {@code sub}. */
    static String isA(String sub) {
        return "u_is_" + sub.replace("::", "__");
    }

    /** Each property of {@code of} that holds plain values, a typed read of {@code row}'s record. */
    private static Map<String, TypedSpec> plain(ModelContext ctx, List<Property> of, TypedVariable row) {
        Type variant = new Type.ClassType(PlatformTypes.VARIANT);
        var one = Multiplicity.Bounded.ONE;
        TypedFunction toOneFn = fn(ctx, com.legend.builtin.Pure.Lite.TRUST_ONE, 1);
        Map<String, TypedSpec> bindings = new LinkedHashMap<>();
        for (Property p : of) {
            if (Type.asClassType(p.type()) instanceof Type.ClassType ct && !PlatformTypes.isVariant(ct)) {
                continue;
            }
            TypedSpec v = get(ctx, column(row, "data", variant), key(p.name()));
            if (p.multiplicity().isMany()) {
                Type any = new Type.ClassType(PlatformTypes.ANY);
                bindings.put(p.name(), new TypedNativeCall(fn(ctx, com.legend.builtin.Pure.Lite.VALUES_IN, 3),
                        List.of(v, new TypedTypeRef(p.type(), ExprType.one(p.type())),
                                new TypedTypeRef(any, new ExprType(any, p.multiplicity()))),
                        new ExprType(p.type(), p.multiplicity())));
                continue;
            }
            if (!PlatformTypes.isVariant(p.type())) {
                // the platform's own to(@T) seam: -> becomes ->> + CAST
                v = new TypedCast(v, p.type(),
                        new ExprType(p.type(), Multiplicity.Bounded.ZERO_ONE), TypedCast.PURE_CAST);
            }
            if (one.equals(p.multiplicity())) {
                // conform to the declared [1] BY EMISSION (toOne erases
                // value-wise in SQL — an absent key stays a NULL cell)
                v = new TypedNativeCall(toOneFn, List.of(v),
                        new ExprType(p.type(), one));
            }
            bindings.put(p.name(), v);
        }
        return bindings;
    }

    /** The key of the list of plain values {@code read} reads of a record, or null where it reads no such list. */
    static @com.legend.base.Nullable String listRead(TypedSpec read) {
        return read instanceof TypedNativeCall c && com.legend.builtin.Pure.AT_LEGEND_LITE_VALUES_IN.contains(c.callee().id())
                && c.args().get(0) instanceof TypedNativeCall get && get.args().get(1) instanceof TypedCString key
                ? key.value() : null;
    }

    private static TypedSpec column(TypedVariable row, String name, Type type) {
        return new TypedPropertyAccess(row, name, ExprType.one(type));
    }

    /** What the record {@code data} holds under {@code key}. */
    private static TypedSpec get(ModelContext ctx, TypedSpec data, String key) {
        // the STRING-key overload (get.pure has two 2-arg forms: String key and Integer index)
        TypedFunction getFn = ctx.findFunction(com.legend.builtin.NativeFn.ResolverForm.VARIANT_GET.fqn())
                .stream()
                .filter(f -> f.parameters().size() == 2 && f.parameters().get(1).type() == Type.Primitive.STRING)
                .findFirst().orElseThrow(() -> new IllegalStateException(
                        "resolver bug: the String-key variant get overload is not in the catalog"));
        return new TypedNativeCall(getFn, List.of(data, new TypedCString(key, ExprType.one(Type.Primitive.STRING))),
                new ExprType(new Type.ClassType(PlatformTypes.VARIANT), Multiplicity.Bounded.ZERO_ONE));
    }

    private static TypedLambda lambda(List<TypedVariable> over, TypedSpec body) {
        return new TypedLambda(over.stream().map(TypedVariable::name).toList(), List.of(body),
                ExprType.one(new Type.FunctionType(
                        over.stream().map(v -> new Type.Param(v.info().type(), v.info().multiplicity())).toList(),
                        new Type.Param(body.info().type(), body.info().multiplicity()))));
    }

    /** The one-argument {@code fqn} over a list of {@code of}. */
    private static TypedFunction fn(ModelContext ctx, String fqn, Type of) {
        return ctx.findFunction(fqn).stream().filter(f -> f.parameters().size() == 1
                && f.parameters().get(0).type().equals(of)).findFirst().orElseThrow(() -> new IllegalStateException(
                        "resolver bug: no '" + fqn + "' over " + of + " in the catalog"));
    }

    private static TypedFunction fn(ModelContext ctx, String fqn, int arity) {
        List<TypedFunction> fns = ctx.findFunction(fqn).stream()
                .filter(f -> f.parameters().size() == arity).toList();
        if (fns.size() != 1) {
            throw new IllegalStateException("resolver bug: expected exactly"
                    + " one " + arity + "-arg '" + fqn + "' in the catalog,"
                    + " found " + fns.size());
        }
        return fns.get(0);
    }

    /** ONE from()-scope entry (StoreResolver.fromContext): the re-scoped
     * Context; the runtime rides ALONGSIDE an explicit mapping (a
     * self-sourced M2M's upstream dispatch needs the candidate set). */
    static StoreResolver.Context fromContext(
            com.legend.compiler.spec.typed.TypedFrom fr,
            StoreResolver.Context outer,
            java.util.Map<String, com.legend.compiler.spec.typed.TypedSpec>
                    letBindings) {
        if (fr.runtimeValue() != null) {
            throw com.legend.compiler.spec.typed.ExecutionContext.notKnown(fr.runtimeValue());
        }
        return scoped(fr, outer, letBindings).withExecutedExtent(fr.executedExtent())
                .withExtentFrame(fr.extentFrame());
    }

    /** {@code outer} as {@code fr} says otherwise. A runtime it names, declared or written as a value, stands alone:
     *  no model connection of the enclosing context's is read under it. */
    private static StoreResolver.Context scoped(com.legend.compiler.spec.typed.TypedFrom fr,
            StoreResolver.Context outer, Map<String, TypedSpec> letBindings) {
        Map<String, String> json = fr.jsonSources();
        boolean ownRuntime = json != null || fr.runtime().isPresent();
        if (!ownRuntime && fr.chainMappings() == null && fr.mapping().isEmpty()) {
            return outer;
        }
        return new StoreResolver.Context(
                fr.mapping().isPresent() ? fr.mapping().get().fullPath()
                        : fr.runtime().isPresent() ? null : outer.explicitMapping(),
                fr.runtime().isPresent() ? fr.runtime().get().fullPath() : outer.runtimeFqn(),
                ownRuntime || fr.chainMappings() != null ? fr.chainMappings() : outer.chainMappings(),
                json != null ? substituteUrlParams(json, letBindings) : ownRuntime ? null : outer.jsonSources(), null);
    }
}
