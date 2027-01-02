// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.edge;

import com.legend.builtin.Pure;
import com.legend.compiler.spec.edition.OutsideAStoreQuery;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.json.Json;
import com.legend.model.FunctionId;
import com.legend.server.LiteV1Api;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * THE ROWS AFTER A STEP, IN LEGEND-ENGINE'S EDITION. Pure's {@code project} and {@code groupBy} of objects have a row
 * for each object reached; legend-engine's SQL joins a step's objects on from the left, so an object that leads to none
 * keeps a row, its values empty. The edition's {@code project} and {@code groupBy} of objects are the functions that
 * answer as the database does ({@link EngineEditionRows}), held by the node; a relation's are Pure's own, and so is
 * every one outside a store query.
 *
 * <p>The data ({@link EngineListOfNothingTest#MODEL}): person {@code a} has two orders; person {@code b} has none.
 */
class EngineRowsAfterAStepTest {

    private static final LiteV1Api.Runner EDGE = EdgeServer.runner(null);

    /** {@code query} executed at legend-engine's door: its JSON answer, with no white space. */
    private static String execute(String query) {
        Map<String, Object> model = new java.util.LinkedHashMap<>();
        model.put("_type", "text");
        model.put("code", EngineListOfNothingTest.MODEL);
        String body = "{\"clientVersion\":\"vX_X_X\",\"function\":" + PureV1Routes.grammarToJsonLambda(query, true).json()
                + ",\"model\":" + Json.toCompact(model) + ",\"context\":{\"_type\":\"BaseExecutionContext\"}}";
        LiteV1Api.Answer a = PureV1Routes.route("/api/pure/v1/execution/execute", null, body, EDGE,
                LiteV1Api.Models.COMPILED);
        assertEquals(200, a.status(), a.json());
        return a.json().replaceAll("\\s", "");
    }

    /** The function each project and groupBy of {@code query}'s own code means, typed at legend-engine's door. */
    private static List<FunctionId> atTheDoor(String query) {
        List<FunctionId> found = new ArrayList<>();
        java.util.ArrayDeque<TypedSpec> todo = new java.util.ArrayDeque<>(
                EngineComparisons.query(com.legend.Compiler.compileModel(EngineListOfNothingTest.MODEL), query).body());
        while (!todo.isEmpty()) {
            TypedSpec n = todo.pop();
            if (n instanceof TypedProject p) {
                found.add(p.function());
            } else if (n instanceof TypedGroupBy g) {
                found.add(g.function());
            }
            n.children().forEach(todo::push);
        }
        return found;
    }

    @Test
    void aProjectAndAGroupByOfObjects_areTheDatabases() {
        assertEquals(Pure.AT_LEGEND_LITE_PROJECT_AS_THE_DATABASE,
                atTheDoor("|t::Person.all().orders->project([o|$o.item], ['i'])->from(t::M, t::RT)"));
        assertEquals(Pure.AT_LEGEND_LITE_PROJECT_AS_THE_DATABASE,
                atTheDoor("|t::Person.all()->project(~[n: p|$p.name])->from(t::M, t::RT)"));
        List<FunctionId> grouped = atTheDoor("|t::Person.all().orders"
                + "->groupBy([o|$o.item], [agg(o|$o.qty, y|$y->sum())], ['i', 't'])->from(t::M, t::RT)");
        assertEquals(1, grouped.size(), grouped.toString());
        assertTrue(Pure.AT_LEGEND_LITE_GROUP_BY_OVER_INSTANCES_AS_THE_DATABASE.contains(grouped.get(0)),
                grouped.toString());
    }

    @Test
    void aRelations_arePuresOwn() {
        List<FunctionId> found = atTheDoor("|t::Person.all()->project(~[n: p|$p.name])"
                + "->groupBy(~[n], ~[c: x|$x.n : y|$y->count()])->from(t::M, t::RT)");
        assertEquals(2, found.size(), found.toString());
        assertTrue(Pure.AT_RELATION_GROUP_BY.contains(found.get(0)), found.toString());
        assertEquals(Pure.AT_LEGEND_LITE_PROJECT_AS_THE_DATABASE.get(0), found.get(1));
    }

    @Test
    void outsideAStoreQuery_arePuresOwn() {
        var ctx = com.legend.Compiler.compileModel(EngineListOfNothingTest.MODEL);
        for (TypedSpec n : EngineComparisons.query(ctx, "|t::Person.all().orders->project([o|$o.item], ['i'])"
                + "->from(t::M, t::RT)").body()) {
            assertEquals(List.of(TypedProject.OF_OBJECTS), functionsOf(OutsideAStoreQuery.all(n, ctx)));
        }
    }

    private static List<FunctionId> functionsOf(TypedSpec n) {
        List<FunctionId> found = new ArrayList<>();
        if (n instanceof TypedProject p) {
            found.add(p.function());
        }
        n.children().forEach(k -> found.addAll(functionsOf(k)));
        return found;
    }

    @Test
    void afterAStep_aProjectKeepsARowForAnOwnerWithNone() {
        String json = execute("|t::Person.all().orders->project([o|$o.item], ['i'])->from(t::M, t::RT)");
        assertTrue(json.contains("[\"pen\"]") && json.contains("[\"ink\"]") && json.contains("[null]"), json);
    }

    @Test
    void afterAStep_aGroupByKeepsAGroupForAnOwnerWithNone() {
        String json = execute("|t::Person.all().orders"
                + "->groupBy([o|$o.item], [agg(o|$o.qty, y|$y->sum())], ['i', 't'])->from(t::M, t::RT)");
        assertTrue(json.contains("[\"pen\",2]") && json.contains("[\"ink\",1]") && json.contains("[null,null]"), json);
    }
}
