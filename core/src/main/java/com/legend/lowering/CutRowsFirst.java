// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.spec.typed.TypedSort;
import java.util.ArrayList;
import java.util.List;

/**
 * A tuning pass: rows that are joined, put in an order and cut are cut before they are joined.
 *
 * <p>A select that reads a table, joins tables to it, sorts the rows by columns of the first table and keeps so many
 * of them makes a database join every row before it finds the few. Where every join keeps each row of its left side
 * (a left join), a row of the first table gives at least one joined row and all of its joined rows have its keys: so
 * the first so many joined rows, in the keys' order, are rows of the first so many of the table. The pass makes those
 * rows a plan of their own, in the order and cut, and leaves the select's own order and cut over the joined rows as
 * they are, since a row may be joined to several.
 *
 * <p>A join that drops unmatched rows, a condition on joined rows and each different row once all change how many
 * joined rows a row of the table gives, to none among them: the pass leaves such a select alone.
 *
 * <p>The joins' conditions and the values made over the joined rows are no longer computed for the rows cut away. One
 * that can raise would raise for such a row no more, so the cut holds only where none can ({@link Plan#uncut}).
 */
final class CutRowsFirst {

    private CutRowsFirst() {
    }

    /** {@code plan} with its first table's rows cut before they are joined, or {@code plan} itself. */
    static Plan of(Plan plan) {
        List<Plan.Step> steps = plan.steps;
        int last = steps.size() - 1;
        if (!(steps.get(0) instanceof Plan.Read table) || !(steps.get(last) instanceof Plan.Cut cut) || cut.keep < 0) {
            return plan;
        }
        // the conditions on the table's own rows say which rows there are to cut: they stay with the table
        int joins = 1;
        while (joins < last && steps.get(joins) instanceof Plan.Filter) {
            joins++;
        }
        int at = joins;
        while (at < last && steps.get(at) instanceof Plan.Join join && join.kind.equals("LEFT")) {
            at++;
        }
        if (at == joins) {
            return plan;
        }
        Plan.Order order = null;
        for (; at < last; at++) {
            if (steps.get(at) instanceof Plan.Order sorted && order == null) {
                order = sorted;
            } else if (!(steps.get(at) instanceof Plan.Compute)) {
                return plan;
            }
        }
        long keep = Math.max(0, cut.skip) + cut.keep;
        if (order == null || keep < 0) {
            return plan;
        }
        List<TypedSort.TypedSortKey> keys = new ArrayList<>(order.reads.length);
        int[] reads = new int[order.reads.length];
        for (int i = 0; i < reads.length; i++) {
            int id = order.reads[i];
            while (!plan.ofATable(id)) {
                id = plan.renamed(id);
            }
            if (plan.readOf(id) != table.number) {
                return plan;
            }
            TypedSort.TypedSortKey key = order.keys.get(i);
            keys.add(new TypedSort.TypedSortKey(plan.nameOf(id), key.ascending(), key.nullOrder()));
            reads[i] = id;
        }
        List<Plan.Step> first = new ArrayList<>(steps.subList(0, joins));
        first.add(new Plan.Order(List.copyOf(keys), reads));
        first.add(new Plan.Cut(-1, keep));
        List<Plan.Step> over = new ArrayList<>(steps.size() - joins + 1);
        over.add(new Plan.Rows(plan.rowsOf(table, first), table.number));
        over.addAll(steps.subList(joins, steps.size()));
        return plan.cutFirst(over);
    }
}
