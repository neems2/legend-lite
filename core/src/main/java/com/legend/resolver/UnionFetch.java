// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedGraphFetch;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSerialize;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.ArrayList;
import java.util.List;

/** A graph fetch of a class whose set is a union with members mapped in Pure: each member answers the fetch from its
 *  own source, and the objects they write are put together in the union's order. */
final class UnionFetch {

    private static final String RESULT = "result";
    private static final String ROW = "u_fetch";

    private UnionFetch() {
    }

    /** The extent {@code fetch} reads, through its own filters alone; null where it does more, or checks what it
     *  reads. */
    static @com.legend.base.Nullable TypedGetAll extent(TypedSerialize fetch) {
        if (fetch.config().isPresent() || !(fetch.source() instanceof TypedGraphFetch tree) || tree.checked()) {
            return null;
        }
        TypedSpec of = tree.source();
        while (of instanceof TypedFilter f) {
            of = f.source();
        }
        return of instanceof TypedGetAll all && all.setId() == null ? all : null;
    }

    /** {@code fetch}, of the member {@code setId} alone. */
    static TypedSpec member(TypedSpec fetch, String setId) {
        return fetch instanceof TypedGetAll all ? new TypedGetAll(all.classFqn(), all.milestoning(),
                all.versionSweep(), all.forEachDate(), all.info(), setId)
                : fetch instanceof TypedSerialize s ? new TypedSerialize(member(s.source(), setId), s.tree(), s.config(),
                        s.info(), s.readThroughExecuteValues())
                : fetch.withChildren(first(fetch, setId));
    }

    private static List<TypedSpec> first(TypedSpec n, String setId) {
        List<TypedSpec> kids = new ArrayList<>(n.children());
        kids.set(0, member(kids.get(0), setId));
        return kids;
    }

    /** The members' answers as one, each member's objects in its own order. */
    static TypedSerializeGraph together(List<TypedSerializeGraph> members) {
        ExprType object = new ExprType(new Type.ClassType(PlatformTypes.VARIANT), Multiplicity.Bounded.ONE);
        List<Type.Column> columns = new ArrayList<>(List.of(new Type.Column(RESULT, object.type(),
                object.multiplicity())));
        for (int i = 0; i < members.size(); i++) {
            for (int k = 0; k < members.get(i).orderKeys().size(); k++) {
                columns.add(new Type.Column(name(i, k), key(members.get(i), k).type(), Multiplicity.Bounded.ZERO_ONE));
            }
        }
        Type.RelationType row = new Type.RelationType(columns);
        ExprType rows = new ExprType(Type.relation(row), Multiplicity.Bounded.ZERO_MANY);
        TypedSpec all = null;
        List<TypedFuncCol> order = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) {
            TypedSerializeGraph member = members.get(i);
            List<TypedFuncCol> read = new ArrayList<>(List.of(read(RESULT, RESULT, row, object)));
            for (int j = 0; j < members.size(); j++) {
                for (int k = 0; k < members.get(j).orderKeys().size(); k++) {
                    ExprType type = new ExprType(key(members.get(j), k).type(), Multiplicity.Bounded.ZERO_ONE);
                    read.add(i == j ? read(name(j, k), member.orderKeys().get(k).name(), row, type)
                            : new TypedFuncCol(name(j, k), over(row, new TypedCollection(List.of(), type)), null));
                }
            }
            for (int k = 0; k < member.orderKeys().size(); k++) {
                String was = member.orderKeys().get(k).name();
                order.add(read((was.startsWith(TypedSerializeGraph.PK_ORDER_PREFIX)
                        ? TypedSerializeGraph.PK_ORDER_PREFIX : "") + name(i, k), name(i, k), row,
                        new ExprType(key(member, k).type(), Multiplicity.Bounded.ZERO_ONE)));
            }
            TypedSpec objects = new TypedProject(member, read, rows);
            all = all == null ? objects : new TypedConcatenate(all, objects, rows);
        }
        TypedSerializeGraph one = members.get(0);
        return new TypedSerializeGraph(java.util.Objects.requireNonNull(all, "a union with no members"), ROW,
                List.of(read(RESULT, RESULT, row, object)), List.of(), one.arrayWrap(), true, one.classFqn(),
                one.info(), false, List.of(), order);
    }

    private static Type.Param key(TypedSerializeGraph member, int k) {
        return member.orderKeys().get(k).fn().functionType().result();
    }

    private static String name(int member, int key) {
        return "u_key_" + member + "_" + key;
    }

    private static TypedFuncCol read(String name, String column, Type.RelationType row, ExprType type) {
        return new TypedFuncCol(name, over(row, new TypedPropertyAccess(new TypedVariable(ROW, ExprType.one(row)),
                column, type)), null);
    }

    private static TypedLambda over(Type.RelationType row, TypedSpec body) {
        return new TypedLambda(List.of(ROW), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(row, Multiplicity.Bounded.ONE)),
                new Type.Param(body.info().type(), body.info().multiplicity()))));
    }
}
