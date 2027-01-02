package com.legend.compiler.spec.typed;

import com.legend.compiler.element.type.ExprType;
import com.legend.model.FunctionId;

import java.util.ArrayList;
import java.util.List;

/**
 * A type-checked {@code project} (engine {@code TypedProject}) &mdash; builds a
 * fresh relation from per-source-element mapping lambdas:
 * {@code project<T,Z>(r:Relation<T>[1], ~[cols]):Relation<Z>[1]} and the
 * class-source {@code project<C,T>(cl:C[*], ~[cols]):Relation<T>[1]}. The legacy
 * TDS form {@code project([lambdas], ['names'])} and bare {@code ~prop} columns
 * <em>desugar</em> into the modern colspec form before checking (engine
 * {@code ProjectChecker} does the same rewrite), so one generic rule types all of
 * them; {@code Z} binds from the checked lambda bodies.
 *
 * @param source  the relation or class collection being projected
 * @param columns the projected columns (alias + checked lambda each), in output order
 * @param info    the result &mdash; {@code Relation<Z>} resolved to the concrete schema
 * @param function the project function it means: Pure's, of a relation or of objects, or the edition's own the
 *                 type-checker chose for a project of objects (legend-engine's {@code projectAsTheDatabase}, which
 *                 keeps a row for an object that a step before it leads to none from). A function, never who is
 *                 asking: a reader of the node's shape reads none of it
 */
public record TypedProject(TypedSpec source, List<TypedFuncCol> columns,
        ExprType info, FunctionId function) implements TypedRelationOp, MeantByItsFunction {

    /** Pure's project of objects. */
    public static final FunctionId OF_OBJECTS =
            FunctionId.of(com.legend.builtin.Pure.PROJECT__C_MANY__FUNC_COL_SPEC_ARRAY_1);

    /** Pure's project of a relation. */
    public static final FunctionId OF_A_RELATION =
            FunctionId.of(com.legend.builtin.Pure.PROJECT__RELATION_1__FUNC_COL_SPEC_ARRAY_1);

    /** The database's project of objects: a row kept for an object that a step leads to none from. */
    public static final FunctionId AS_THE_DATABASE =
            com.legend.builtin.Pure.AT_LEGEND_LITE_PROJECT_AS_THE_DATABASE.get(0);

    public TypedProject {
        columns = List.copyOf(columns);
        java.util.Objects.requireNonNull(function, "a project names the project function it means");
    }

    /** A project the planner makes for itself, to read values of {@code source}: Pure's of a relation where it is
     *  one; of objects, the database's, which keeps a row for an object that a step leads to none from, for the
     *  reader of the values to drop. One that stands for a project the user wrote carries that one's function. */
    public static TypedProject planned(TypedSpec source, List<TypedFuncCol> columns, ExprType info) {
        return new TypedProject(source, columns, info, rows(source) ? OF_A_RELATION : AS_THE_DATABASE);
    }

    /** Whether {@code source} is a relation's rows, not objects. */
    static boolean rows(TypedSpec source) {
        com.legend.compiler.element.type.Type of = source.info().type();
        return com.legend.compiler.element.type.Type.isRelation(of)
                || of instanceof com.legend.compiler.element.type.Type.RelationType;
    }

    /** This project meaning {@code function}. */
    @Override
    public TypedProject meaning(FunctionId function) {
        return new TypedProject(source, columns, info, function);
    }

    @Override
    public List<TypedSpec> children() {
        List<TypedSpec> out = new ArrayList<>();
        out.add(source);
        columns.forEach(c -> out.add(c.fn()));
        return out;
    }

    /** The {@code .columns.documentation} static fold: col()'s doc
     * metadata per column (String[0..1] — undocumented columns flatten
     * away). Consumed by the Typer's in-query arm and the K-side
     * splice hook's marker resolution. */
    public TypedSpec docsFold() {
        java.util.List<TypedSpec> docs = new java.util.ArrayList<>();
        for (TypedFuncCol fc : columns) {
            if (fc.documentation() != null) {
                docs.add(new TypedCString(fc.documentation(),
                        com.legend.compiler.element.type.ExprType.one(
                                com.legend.compiler.element.type
                                        .Type.Primitive.STRING)));
            }
        }
        return new TypedCollection(docs,
                new com.legend.compiler.element.type.ExprType(
                        com.legend.compiler.element.type.Type.Primitive.STRING,
                        new com.legend.compiler.element.type.Multiplicity
                                .Bounded(docs.size(), docs.size())));
    }

    @Override
    public TypedSpec withChildren(java.util.List<TypedSpec> kids) {
        TypedSpec.expectChildren(kids, 1 + columns.size(), "TypedProject");
        java.util.List<TypedFuncCol> cs = new java.util.ArrayList<>(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            TypedFuncCol c = columns.get(i);
            cs.add(new TypedFuncCol(c.name(), (TypedLambda) kids.get(1 + i), c.documentation()));
        }
        return new TypedProject(kids.get(0), cs, info, function);
    }
    @Override
    public TypedSpec withInfo(ExprType info) {
        return new TypedProject(source, columns, info, function);
    }
}
