// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import static com.legend.resolver.SourceExprs.over;
import static com.legend.resolver.SourceExprs.path;
import static com.legend.resolver.SourceExprs.toOne;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNewInstance;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntSupplier;

/** Sets some of whose lines are exploded ({@code p*: $src.list.x}): each makes an object of each element of the one list
 *  those lines read. */
final class ExplodedSets {

    private final ClassSources sources;
    private final SourceExprs exprs;
    private final StoreResolver.Context context;
    private final IntSupplier fresh;
    private final Function<ClassSources.PureSet, ClassSource> sourceOf;

    ExplodedSets(ClassSources sources, StoreResolver.Context context, IntSupplier fresh,
            Function<ClassSources.PureSet, ClassSource> sourceOf) {
        this.sources = sources;
        this.exprs = new SourceExprs(sources.ctx());
        this.context = context;
        this.fresh = fresh;
        this.sourceOf = sourceOf;
    }

    /** What {@code set} was made of; null where it is no set of this. */
    @com.legend.base.Nullable Exploded of(ClassSources.PureSet set) {
        return explosions.get(set);
    }

    /** What an exploded set maps from as written, the list whose elements its objects are of, as it is written
     *  ({@code read}) and a row an element ({@code list}), and the property an element reaches its owner by. */
    record Exploded(ClassSources.PureSet written, TypedSpec list, TypedLambda read, String owner) {

        /** What {@code reads}, of an element, reads of its owner. */
        ConstraintReads ofOwner(ConstraintReads reads) {
            ConstraintReads out = reads.childOrNone(owner).copy();
            ConstraintReads element = new ConstraintReads();
            reads.children().forEach((property, below) -> {
                if (!property.equals(owner)) {
                    element.child(property).add(below);
                }
            });
            ConstraintReads.read(read, List.of(out)).forEach(e -> e.add(element));
            return out;
        }
    }

    private final Map<ClassSources.PureSet, Exploded> explosions = new java.util.IdentityHashMap<>();

    /** {@code set}, whose exploded lines give each object one value of a list, as a set over the elements of the one
     *  list of objects they all read: what else it reads of its source is read of the element's owner. */
    ClassSources.PureSet exploded(ClassSources.PureSet set) {
        if (set.exploded().stream().allMatch(p -> oneValue(java.util.Objects.requireNonNull(
                set.ctor().properties().get(p)), set.srcVar()))) {
            // one value each: one object, as if the lines were not exploded
            return new ClassSources.PureSet(set.mappingFqn(), set.classFqn(), set.setId(), set.extent(), set.srcVar(),
                    set.ctor(), set.from(), List.of(), set.versions());
        }
        TypedSpec list = null;
        for (String property : set.exploded()) {
            TypedSpec from = many(java.util.Objects.requireNonNull(set.ctor().properties().get(property)), set.srcVar());
            if (from == null) {
                throw new SourceQueries.Cannot("the exploded property " + property + " is not read off one list of its source");
            }
            if (list != null && !list.equals(from)) {
                throw new SourceQueries.Cannot("its exploded properties are read off two lists");
            }
            list = from;
        }
        TypedSpec read = java.util.Objects.requireNonNull(list);
        boolean plain = !(Type.asClassType(read.info().type()) instanceof Type.ClassType);
        Type.ClassType element = plain ? new Type.ClassType(com.legend.compiler.element.type.PlatformTypes.ANY)
                : (Type.ClassType) java.util.Objects.requireNonNull(Type.asClassType(read.info().type()));
        // the values of a plain list, each a row
        TypedSpec all = !plain ? read : new TypedPropertyAccess(((TypedPropertyAccess) read).source(),
                JsonSourceFrame.EACH + ((TypedPropertyAccess) read).property(), new ExprType(element,
                Multiplicity.Bounded.ZERO_MANY));
        TypedVariable e = new TypedVariable("_e" + fresh.getAsInt(), ExprType.one(element));
        TypedSpec one = !plain ? e : new TypedPropertyAccess(e, JsonSourceFrame.VALUE, ExprType.one(read.info().type()));
        if (sources.contextOf(set, context) != null) {
            throw new SourceQueries.Cannot("its source is no JSON document");
        }
        ClassSource owners = sourceOf.apply(set);
        var link = sources.sourceLink(List.of("owner", set.mappingFqn(), set.classFqn(), String.valueOf(set.setId()),
                context), element.fqn(), "owner", set.from().fqn(), Multiplicity.Bounded.ONE,
                com.legend.model.AssociationDefinition.toOne("owner." + set.classFqn(), "owner", element.fqn(),
                        set.from().fqn()), () -> sameKeys(element, set.from(), owners), () -> owners);
        TypedSpec owner = new TypedPropertyAccess(e, link.property(), ExprType.one(set.from()));
        Map<String, TypedSpec> lines = new java.util.LinkedHashMap<>();
        set.ctor().properties().forEach((property, line) -> lines.put(property, set.exploded().contains(property)
                ? com.legend.compiler.spec.typed.TypedSubst.apply(ofElement(line, read, one), Map.of(set.srcVar(), owner))
                : com.legend.compiler.spec.typed.TypedSubst.apply(line, Map.of(set.srcVar(), owner))));
        TypedVariable s = new TypedVariable(set.srcVar(), ExprType.one(set.from()));
        TypedSpec extent = new TypedMap(set.extent(), over(s, all), new ExprType(element,
                Multiplicity.Bounded.ZERO_MANY));
        // an object of the source with no element makes none
        TypedVariable x = new TypedVariable("_x" + fresh.getAsInt(), ExprType.one(element));
        Type.Column key = JsonSourceFrame.keysOf(owners).get(0);
        extent = new TypedFilter(extent, over(x, new TypedNativeCall(new Callees(sources.ctx()).isNotEmpty(),
                List.of(new TypedPropertyAccess(x, JsonSourceFrame.KEY + key.name(), new ExprType(key.type(),
                        Multiplicity.Bounded.ZERO_ONE))), ExprType.one(Type.Primitive.BOOLEAN))), extent.info(),
                TypedFilter.Stamp.NONE);
        ClassSources.PureSet out = new ClassSources.PureSet(set.mappingFqn(), set.classFqn(), set.setId(), extent,
                e.name(), new TypedNewInstance(set.classFqn(), lines, set.ctor().info(), set.ctor().evaluation()),
                element);
        explosions.put(out, new Exploded(set, all, over(s, read), link.property()));
        return out;
    }

    /** Whether {@code line} is one value of {@code src}, always there, and no list's. */
    private static boolean oneValue(TypedSpec line, String src) {
        TypedSpec value = Pipelines.unwrapToOne(line);
        return value.info().multiplicity().equals(Multiplicity.Bounded.ONE) && many(value, src) == null;
    }

    /** The first list of objects {@code line} reads of {@code src}; null where it reads none. */
    private static @com.legend.base.Nullable TypedSpec many(TypedSpec line, String src) {
        if (line instanceof TypedPropertyAccess pa && !toOne(pa) && path(pa.source(), src)
                && (Type.asClassType(pa.info().type()) instanceof Type.ClassType
                        || many(pa.source(), src) == null && toOne(pa.source()))) {
            TypedSpec below = many(pa.source(), src);
            return below != null ? below : pa;
        }
        for (TypedSpec k : line.children()) {
            TypedSpec found = many(k, src);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static TypedSpec ofElement(TypedSpec line, TypedSpec list, TypedSpec e) {
        return line.equals(list) ? e : line.mapChildren(k -> ofElement(k, list, e));
    }

    private TypedLambda sameKeys(Type.ClassType element, Type.ClassType of, ClassSource owners) {
        TypedVariable a = new TypedVariable("_a" + fresh.getAsInt(), ExprType.one(element));
        TypedVariable b = new TypedVariable("_b" + fresh.getAsInt(), ExprType.one(of));
        TypedSpec all = null;
        for (Type.Column k : JsonSourceFrame.keysOf(owners)) {
            String key = JsonSourceFrame.KEY + k.name();
            all = exprs.and(all, new TypedNativeCall(java.util.Objects.requireNonNull(new Callees(sources.ctx()).equal()),
                    List.of(new TypedPropertyAccess(a, key, ExprType.one(k.type())),
                            new TypedPropertyAccess(b, key, ExprType.one(k.type()))),
                    ExprType.one(Type.Primitive.BOOLEAN)));
        }
        return new TypedLambda(List.of(a.name(), b.name()), List.of(java.util.Objects.requireNonNull(all)),
                ExprType.one(new Type.FunctionType(List.of(new Type.Param(element, Multiplicity.Bounded.ONE),
                        new Type.Param(of, Multiplicity.Bounded.ONE)),
                        new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE))));
    }
}
