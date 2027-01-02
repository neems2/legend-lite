package com.legend.compiler.spec.typed;

import com.legend.compiler.element.type.ExprType;
import com.legend.model.FunctionId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A type-checked {@code groupBy} (engine {@code TypedGroupBy}) &mdash;
 * {@code groupBy<T,Z,K,V,R>(r, cols:ColSpec(Array)<Z⊆T>, agg:AggColSpec(Array)<…,R>)
 * :Relation<Z+R>[1]} and the class-source form (whose keys carry extraction
 * lambdas). Keys are validated by the {@code ⊆} constraint; each aggregate's type
 * comes from its reduce body; the output schema is {@code resolveOutput(Z+R)}
 * (keys first, aggregates after) &mdash; signature-driven throughout.
 *
 * @param source the relation or class collection being grouped
 * @param keys   the group keys (a column name, plus the extraction lambda for class sources)
 * @param aggs   the aggregate columns
 * @param info   the result &mdash; {@code Z+R} resolved
 * @param function the groupBy function it means: Pure's, of a relation or of objects, or the edition's own the
 *                 type-checker chose for a groupBy of objects (legend-engine's {@code groupByOverInstancesAsTheDatabase},
 *                 which keeps a row for an object that a step before it leads to none from). A function, never who
 *                 is asking: a reader of the node's shape reads none of it
 */
public record TypedGroupBy(TypedSpec source, List<GroupKey> keys, List<TypedAggCol> aggs,
                           ExprType info, FunctionId function) implements TypedRelationOp, MeantByItsFunction {

    /** Pure's groupBy of a relation. */
    public static final FunctionId OF_A_RELATION = FunctionId.of(
            com.legend.builtin.Pure.GROUP_BY__RELATION_1__COL_SPEC_ARRAY_1__AGG_COL_SPEC_ARRAY_1);

    /** The database's groupBy of objects: a row kept for an object that a step leads to none from. */
    public static final FunctionId AS_THE_DATABASE =
            com.legend.builtin.Pure.AT_LEGEND_LITE_GROUP_BY_OVER_INSTANCES_AS_THE_DATABASE.get(0);

    public TypedGroupBy {
        keys = List.copyOf(keys);
        aggs = List.copyOf(aggs);
        Objects.requireNonNull(function, "a groupBy names the groupBy function it means");
    }

    /** A groupBy the planner makes for itself, to reduce values of {@code source}: Pure's of a relation where it is
     *  one; of objects, the database's, as {@link TypedProject#planned} is. */
    public static TypedGroupBy planned(TypedSpec source, List<GroupKey> keys, List<TypedAggCol> aggs, ExprType info) {
        return new TypedGroupBy(source, keys, aggs, info, TypedProject.rows(source) ? OF_A_RELATION : AS_THE_DATABASE);
    }

    /** This groupBy meaning {@code function}. */
    @Override
    public TypedGroupBy meaning(FunctionId function) {
        return new TypedGroupBy(source, keys, aggs, info, function);
    }

    /** One group key: its output column name, and the extraction lambda for class-source groupBy. */
    public record GroupKey(String column, Optional<TypedLambda> fn) {
        public GroupKey {
            Objects.requireNonNull(column, "column");
            Objects.requireNonNull(fn, "fn");
        }
    }

    @Override
    public List<TypedSpec> children() {
        List<TypedSpec> out = new ArrayList<>();
        out.add(source);
        keys.forEach(k -> k.fn().ifPresent(out::add));
        aggs.forEach(a -> {
            out.add(a.map());
            out.add(a.reduce());
            a.order().forEach(o -> out.add(o.key()));
        });
        return out;
    }

    @Override
    public TypedSpec withChildren(java.util.List<TypedSpec> kids) {
        int i = 1;
        java.util.List<GroupKey> ks = new java.util.ArrayList<>(keys.size());
        for (GroupKey k : keys) {
            ks.add(k.fn().isPresent()
                    ? new GroupKey(k.column(), java.util.Optional.of(
                            (TypedLambda) kids.get(i++)))
                    : k);
        }
        java.util.List<TypedAggCol> as = new java.util.ArrayList<>(aggs.size());
        for (TypedAggCol a : aggs) {
            TypedLambda m = (TypedLambda) kids.get(i++);
            TypedLambda r = (TypedLambda) kids.get(i++);
            java.util.List<TypedAggCol.AggOrder> os = new java.util.ArrayList<>(a.order().size());
            for (TypedAggCol.AggOrder o : a.order()) {
                os.add(new TypedAggCol.AggOrder((TypedLambda) kids.get(i++), o.ascending(), o.nullOrder()));
            }
            as.add(new TypedAggCol(a.name(), m, r, os));
        }
        TypedSpec.expectChildren(kids, i, "TypedGroupBy");
        return new TypedGroupBy(kids.get(0), ks, as, info, function);
    }
    @Override
    public TypedSpec withInfo(ExprType info) {
        return new TypedGroupBy(source, keys, aggs, info, function);
    }
}
