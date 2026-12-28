import re
exec(open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/c2a.py').read().split("O='compiler/spec/Overloads.java'")[0])
out['compiler/spec/RowView.java']='''// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.protocol.spec.AppliedProperty;
import com.legend.protocol.spec.Variable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What a variable of an expression a person wrote stands for, where that is a set's row.
 *
 * @param row     the row
 * @param whole   whether the variable itself is the row; if not, the row holds the properties of an instance and the
 *                variable alone is nothing
 * @param reads   what a property of the variable is read as, made anew where it is read; one with no entry is the
 *                row's own, under its name
 * @param through the same of what a property of the variable leads to, where a row beside this one holds that
 */
public record RowView(TypedSpec row, boolean whole, Map<String, Supplier<TypedSpec>> reads,
        Map<String, Map<String, Supplier<TypedSpec>>> through) {

    private static final String OWN = "'";

    public RowView {
        Objects.requireNonNull(row, "row");
        reads = Collections.unmodifiableMap(new LinkedHashMap<>(reads));
        through = Collections.unmodifiableMap(new LinkedHashMap<>(through));
    }

    /** {@code row}, every property of which is its own, under its name. */
    public static RowView of(TypedSpec row) {
        return of(row, Map.of());
    }

    /** {@code row}, but for the properties of {@code reads}. */
    public static RowView of(TypedSpec row, Map<String, Supplier<TypedSpec>> reads) {
        return new RowView(row, true, reads, Map.of());
    }

    /**
     * The name of a row that an expression a person wrote reads by another name. No binder of the expression takes it,
     * nor of a function written into it: Pure spells it in quotes alone, and a scope that holds the row refuses to bind
     * it again.
     */
    public static String own(String name) {
        return name + OWN;
    }

    /** Whether {@code name} is spelled as a row's {@link #own}. */
    static boolean isOwn(String name) {
        return name.endsWith(OWN);
    }

    /** What {@code read} is read as where it is of a variable that stands for a row ({@code views}, by name), or of what
     *  a property of one leads to; null for any other property. */
    static @Nullable Supplier<TypedSpec> of(AppliedProperty read, Function<String, @Nullable RowView> views) {
        if (read.receiver() instanceof Variable v) {
            RowView view = views.apply(v.name());
            return view == null ? null : view.reads().get(read.property());
        }
        if (read.receiver() instanceof AppliedProperty inner && inner.receiver() instanceof Variable v) {
            RowView view = views.apply(v.name());
            Map<String, Supplier<TypedSpec>> beside = view == null ? null : view.through().get(inner.property());
            return beside == null ? null : beside.get(read.property());
        }
        return null;
    }
}
'''
sub('compiler/spec/Typer.java','''        RowView view = RowView.of(ap.receiver(), env::view);
        java.util.function.Supplier<TypedSpec> setRead = view == null ? null : view.reads().get(ap.property());
''','''        java.util.function.Supplier<TypedSpec> setRead = RowView.of(ap, env::view);
''')
sub('compiler/spec/SpecCompiler.java','''            scope = scope.withView(held.getKey(), instance.info(),
                    new RowView(instance, true, reads, java.util.Map.of()));
''','''            scope = scope.withView(held.getKey(), instance.info(), RowView.of(instance, reads));
''')
B='compiler/spec/BodyBuilder.java'
sub(B,'''        return value instanceof TypedNativeCall call && NativeFn.VariantFn.of(call.callee().id())
                .filter(fn -> fn == NativeFn.VariantFn.VARIANT_GET).isPresent();
''','''        return value instanceof TypedNativeCall call && NativeFn.ResolverForm.of(call.callee().id())
                .filter(form -> form == NativeFn.ResolverForm.VARIANT_GET).isPresent();
''')
R1='normalizer/RelationReads.java'
cut(R1,'''    /** The view of a condition's variable that is {@code row}:''','''    /** The reads of one row.''','''    /** The view of a condition's variable that is {@code row}: every property the condition reads of it, stated. */
    RowView over(BodyBuilder b, TypedSpec row) {
        Map<String, Supplier<TypedSpec>> own = new LinkedHashMap<>();
        reads.forEach((property, read) -> own.put(property, () -> over(b, row, read)));
        Map<String, Map<String, Supplier<TypedSpec>>> ends = new LinkedHashMap<>();
        through.forEach((slot, columns) -> {
            Map<String, Supplier<TypedSpec>> leaves = new LinkedHashMap<>();
            columns.forEach((property, column) -> leaves.put(property, () -> b.read(b.read(row, slot), column)));
            ends.put(slot, leaves);
        });
        return new RowView(row, false, own, ends);
    }

    private static TypedSpec over(BodyBuilder b, TypedSpec row, Read read) {
        return switch (read) {
            case Column column -> {
                TypedSpec value = b.read(row, column.name());
                yield column.one() ? b.one(value) : value;
            }
            case Expression bound -> b.written(bound.written(), Map.of("src", RowView.of(row)));
            case Derived derived -> b.written(derived.body(), Map.of("this", derived.ofThis().over(b, row)));
        };
    }

''')
sub(R1,'import com.legend.compiler.spec.BodyBuilder;\n','import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.compiler.spec.RowView;\n')
sub(R1,'import java.util.Map;\n','import java.util.Map;\nimport java.util.function.Supplier;\n')
A='normalizer/ResolvedAssociation.java'
sub(A,'Map<String, BodyBuilder.View> views','Map<String, RowView> views')
sub(A,'import com.legend.compiler.spec.BodyBuilder;\n','import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.compiler.spec.RowView;\n')
X='normalizer/XStorePureEnds.java'
sub(X,'Map<String, BodyBuilder.View> views','Map<String, RowView> views')
sub(X,'private static BodyBuilder.View view(','private static RowView view(')
sub(X,'''        Map<String, TypedSpec> locals = new LinkedHashMap<>();
        for (String local : end.locals()) {
            locals.put(local, b.exact(Pure.Lite.LEGACY_LOCAL_PROPERTY, row, b.text(local)));
        }
        return b.whole(row, locals);
''','''        Map<String, java.util.function.Supplier<TypedSpec>> locals = new LinkedHashMap<>();
        for (String local : end.locals()) {
            locals.put(local, () -> b.exact(Pure.Lite.LEGACY_LOCAL_PROPERTY, row, b.text(local)));
        }
        return RowView.of(row, locals);
''')
sub(X,'import com.legend.compiler.spec.BodyBuilder;\n','import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.compiler.spec.RowView;\n')
sub('normalizer/M2mRouteGuards.java','return b.field(pb.propertyName(), true, null, () -> b.written(pb.expression()));','return b.fieldAsWritten(pb.propertyName(), true, null, pb.expression(), row);')
sub('normalizer/M2mRouteGuards.java','            ResolvedMapping md, boolean collides) {\n','            ResolvedMapping md, boolean collides, com.legend.compiler.spec.typed.TypedSpec row) {\n')
s=rd('resolver/AssociationJoins.java'); assert s.count('BodyBuilder.own(')==2
s=s.replace('BodyBuilder.own(','RowView.own(').replace('import com.legend.compiler.spec.BodyBuilder;','import com.legend.compiler.spec.RowView;')
out['resolver/AssociationJoins.java']=s
sub('normalizer/AssociationSynthesis.java','''            return new com.legend.model.NodeBody(b.linked(at.a().rows(b, md.views()), at.b().rows(b, md.views()),
                    (src, tgt) -> predicate(b, landed, at.a().table(), swap ? tgt : src, swap ? src : tgt, md)));
''','''            return b.linked(at.a().rows(b, md.views()), at.b().rows(b, md.views()),
                    (src, tgt) -> predicate(b, landed, at.a().table(), swap ? tgt : src, swap ? src : tgt, md));
''')
U='normalizer/UnionSynthesis.java'
sub(U,'static com.legend.model.FunctionBody synthInheritance(','static TypedSpec synthInheritance(')
sub(U,'return new com.legend.model.NodeBody(stackBody(b, members));','return stackBody(b, members);')
W='normalizer/SetWalk.java'
s=rd(W); s=s.replace('import com.legend.model.SetBody;\n',''); s=re.sub(r'\bSetBody\b','TypedSpec',s); out[W]=s
N='normalizer/MappingNormalizer.java'
sub(N,'case ClassMapping.Pure pcm -> b -> new com.legend.model.NodeBody(synthM2M(b, md, pcm));','case ClassMapping.Pure pcm -> b -> synthM2M(b, md, pcm);')
sub(N,'case ClassMapping.Union u -> b -> new com.legend.model.NodeBody(UnionSynthesis.synthUnion(b, md, u));','case ClassMapping.Union u -> b -> UnionSynthesis.synthUnion(b, md, u);')
sub(N,'''            case ClassMapping.RelationFunction rf ->
                    b -> new com.legend.model.NodeBody(synthRelationFunction(b, md, rf));
''','''            case ClassMapping.RelationFunction rf -> b -> synthRelationFunction(b, md, rf);
''')
sub(N,'static com.legend.model.FunctionBody synthXStore(','static TypedSpec synthXStore(')
sub(N,'static com.legend.model.FunctionBody synthModelJoin(','static TypedSpec synthModelJoin(')
sub(N,'return new com.legend.model.NodeBody(XStorePureEnds.linked(b, md, xs, resolved, selfAssoc, endA, endB));','return XStorePureEnds.linked(b, md, xs, resolved, selfAssoc, endA, endB);')
sub(N,'''        TypedSpec body = b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> lines.get(0).over(b, thatFirst ? tgt : src, thatFirst ? src : tgt));
        return new com.legend.model.NodeBody(body);
''','''        return b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> lines.get(0).over(b, thatFirst ? tgt : src, thatFirst ? src : tgt));
''')
sub(N,'''        TypedSpec body = b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> condition.over(b, src, tgt));
        return new com.legend.model.NodeBody(body);
''','''        return b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> condition.over(b, src, tgt));
''')
sub(N,'''    /** The body of the function {@code rcm} is written as: a table's or a view's set as its record
     *  ({@link com.legend.model.SetBody}). */
    static com.legend.model.SetBody synthRelational(BodyBuilder b, ResolvedMapping md,
                                                    ClassMapping.Relational rcm,
                                                    Set<String> mapped) {
''','''    /** The body of the function of {@code rcm}, a table's or a view's set. */
    static TypedSpec synthRelational(BodyBuilder b, ResolvedMapping md, ClassMapping.Relational rcm,
            Set<String> mapped) {
''')
sub(N,'TypedSpec source = md.views().body(view);','TypedSpec source = md.views().rows(b, view);')
# M2M
sub(N,'source = b.filter(source, "src", row -> b.written(filter));','source = b.filter(source, "src", row -> b.written(filter, row));')
sub(N,'M2mRouteGuards.localField(b, pb, resolved.target(), md, local.collides()));','M2mRouteGuards.localField(b, pb, resolved.target(), md, local.collides(), row));')
sub(N,'''                case ResolvedPure.Value value -> fields.merge(value.key(), b.field(value.key(), false, null,
                        () -> value.decode() == null ? m2mPropertyValue(b, pb, value.valueClass(), md)
                                : m2mEnumeration(b, pb, pcm.className(), value.decode())),
                        (held, next) -> held.refused() ? held : next);
''','''                case ResolvedPure.Value value -> fields.merge(value.key(), m2mField(b, value, pcm.className(), md, row),
                        (held, next) -> held.refused() ? held : next);
''')
sub(N,'''    private static TypedSpec m2mEnumeration(BodyBuilder b, ClassMapping.Pure.PropertyBinding pb, String ownerClassFqn,
            EnumerationMapping em) {
''','''    private static TypedSpec m2mEnumeration(BodyBuilder b, ClassMapping.Pure.PropertyBinding pb, String ownerClassFqn,
            EnumerationMapping em, TypedSpec row) {
''')
sub(N,'return b.map(b.written(pb.expression()), "given", given -> decode(b, em, given,','return b.map(b.written(pb.expression(), row), "given", given -> decode(b, em, given,')
cut(N,'''    /** The value of {@code pb}, a line of a property whose class is {@code innerFqn} where its value is an object. */''',
'''        // No recursion happens here (the cast DEFERS the child to the graph),''','''    /** What a line of a Pure set of {@code owner} gives its property. */
    private static BodyBuilder.Field m2mField(BodyBuilder b, ResolvedPure.Value line, String owner, ResolvedMapping md,
            TypedSpec row) {
        ClassMapping.Pure.PropertyBinding pb = line.written();
        EnumerationMapping decode = line.decode();
        if (decode != null) {
            return b.field(line.key(), false, null, () -> m2mEnumeration(b, pb, owner, decode, row));
        }
        String innerFqn = line.valueClass();
        String setId = innerFqn == null ? null : M2mRouteGuards.handedTo(pb, innerFqn);
        // a primitive value, or an object no set takes: the value as written, passed through (the typer checks its
        // type against the property's: register m2m-passthrough-refused-at-build)
        return setId == null || !md.writes(setId) ? b.fieldAsWritten(line.key(), false, null, pb.expression(), row)
                : b.field(line.key(), false, null, () -> handed(b, pb, java.util.Objects.requireNonNull(innerFqn),
                        setId, md, row));
    }

    /** The value of {@code pb}, a line of a property of the class {@code innerFqn}, handed to the set {@code setId}. */
    private static TypedSpec handed(BodyBuilder b, ClassMapping.Pure.PropertyBinding pb, String innerFqn, String setId,
            ResolvedMapping md, TypedSpec row) {
''')
sub(N,'return b.handed(b.written(pb.expression()), set == null ? innerFqn : set.className(), setId,','return b.handed(b.written(pb.expression(), row), set == null ? innerFqn : set.className(), setId,')
# relation functions
sub(N,'''                        ClassDefinition.PropertyDefinition stored = value.stored().get();
                        fields.put(property, b.field(property, false, stored,
                                () -> relationValue(b, value, document, truth(stored), row)));
''','''                        fields.put(property, relationField(b, value, document, row));
''')
cut(N,'''    /** What a column or an expression line of a Relation set reads of {@code row}, through its {@code document} where it''',
'''    /**
     * XStore association over two ends with rows''','''    /** What a column or an expression line of a Relation set, over {@code row}, gives its property, through its
     *  {@code document} where it has one. */
    private static BodyBuilder.Field relationField(BodyBuilder b, ResolvedRelation.Value value,
            BoundDocument.@com.legend.base.Nullable Shape document, TypedSpec row) {
        ClassMapping.RelationFunction.Col c = value.written();
        ClassDefinition.PropertyDefinition stored = value.stored().get();
        ValueSpecification expression = c.expr();
        EnumerationMapping enumeration = value.enumeration();
        boolean truths = expression != null && truth(stored) && holdsTruths(expression);
        if (expression != null && !truths && enumeration == null && document == null) {
            return b.fieldAsWritten(c.property(), false, stored, expression, row);
        }
        return b.field(c.property(), false, stored, () -> {
            TypedSpec read = expression == null ? b.read(row, java.util.Objects.requireNonNull(c.column(),
                    "column read on an embedded ~func col"))
                    : truths ? truths(b, expression, row) : b.written(expression, row);
            if (enumeration != null) {
                read = decode(b, enumeration, read, null);
            }
            return document == null ? read : BoundDocument.instance(b, document, read);
        });
    }

''')
cut(N,'''    /** {@code value}, which a person wrote for a property, {@code truth} where that is a Boolean. */''','''        if (!(written instanceof AppliedFunction af)''','''    /** Whether {@code written}, which a person wrote for a Boolean property, holds the string 'true' or 'false' for a
     *  truth: it is one, or an {@code if} of two one-expression branches of no parameter of which either does. */
    private static boolean holdsTruths(ValueSpecification written) {
        if (written instanceof CString cs) {
            return cs.value().equals("true") || cs.value().equals("false");
        }
        List<ValueSpecification> branches = branches(written);
        return !branches.isEmpty() && (holdsTruths(branches.get(0)) || holdsTruths(branches.get(1)));
    }

    /** {@code written}, over {@code row}, each such string the truth it spells ({@link RelOpTranslator#truths}, of an
     *  operation). */
    private static TypedSpec truths(BodyBuilder b, ValueSpecification written, TypedSpec row) {
        if (!holdsTruths(written)) {
            return b.written(written, row);
        }
        if (written instanceof CString cs) {
            return b.truth(cs.value().equals("true"));
        }
        List<ValueSpecification> branches = branches(written);
        return b.choice(b.written(((AppliedFunction) written).parameters().get(0), row),
                truths(b, branches.get(0), row), truths(b, branches.get(1), row));
    }

    /** What each branch of {@code written} answers, an {@code if} of two branches of one expression and no parameter;
     *  none of any other expression. */
    private static List<ValueSpecification> branches(ValueSpecification written) {
''')
sub(N,'''                || second.body().size() != 1) {
            return null;
        }
        TypedSpec then = truths(b, first.body().get(0));
        TypedSpec otherwise = truths(b, second.body().get(0));
        return then == null && otherwise == null ? null : b.choice(b.written(af.parameters().get(0)),
                then != null ? then : b.written(first.body().get(0)),
                otherwise != null ? otherwise : b.written(second.body().get(0)));
    }
''','''                || second.body().size() != 1) {
            return List.of();
        }
        return List.of(first.body().get(0), second.body().get(0));
    }
''')
for f,s in out.items():
    open(R+f,'w').write(s)
print('written', list(out))
