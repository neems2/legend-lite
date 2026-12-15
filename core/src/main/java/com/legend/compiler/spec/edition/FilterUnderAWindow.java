// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec.edition;

import com.legend.base.Nullable;
import com.legend.model.FunctionId;
import com.legend.platform.CoreFn;
import com.legend.protocol.spec.AppliedFunction;
import com.legend.protocol.spec.AppliedProperty;
import com.legend.protocol.spec.ColSpec;
import com.legend.protocol.spec.ColSpecArray;
import com.legend.protocol.spec.LambdaFunction;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A FILTER WRITTEN AFTER AN EXTEND, AS ITS EDITION MEANS IT (the user, 2026-12-13: "The rule is that each edition is
 * faithful to its upstream - pure edition to pure and engine edition to engine - lite I think we said to use Pure
 * mostly"). {@code r->extend(w, agg)->filter(f)} computes the extend's window over every row of {@code r} and then
 * keeps the rows {@code f} keeps: legend-pure's meaning (its interpreter), lite's, and legend-engine's for every
 * extend but the one its SQL generator leaves unwrapped -- one aggregate column over a window, whose select a filter
 * after it shares, as its WHERE, so the window reads only the rows the filter keeps. A plain extend (no window) or a
 * select of columns between them shares that select too (legend-engine 4.145.0 on H2 and DuckDB, 2026-12-13:
 * {@code ->extend(~d:x|$x.ID * 2)} and {@code ->select(~[ID, salary, s])} between, the filter still first; a filter
 * of the window's own column is a QUALIFY, after it). Where the code's edition names the extend
 * ({@link EditionRows#filteredUnderTheirWindows}) and the filter reads only columns of the extend's source that each
 * step between keeps, the call is the filter under the extend, {@code r->filter(f)->extend(w, agg)->...}: ordinary
 * calls that mean the same in every edition, typed as written. Anything else is itself, and the lowering computes the
 * window first.
 */
public final class FilterUnderAWindow {

    private FilterUnderAWindow() {
    }

    /** {@code filter}, a call of {@code filter} written in {@code edition}'s code, as the filter under the extend it
     *  follows where the edition reads it there; null where it is itself. Read from the calls as written, before they
     *  are typed: which extend the filter follows is the extend's written form ({@link #windowExtend}). */
    public static @Nullable AppliedFunction reordered(Edition edition, AppliedFunction filter) {
        if (filter.parameters().size() != 2
                || !(filter.parameters().get(1) instanceof LambdaFunction predicate)
                || predicate.parameters().size() != 1) {
            return null;
        }
        String row = predicate.parameters().get(0).name();
        Set<String> reads = new HashSet<>();
        for (ValueSpecification step : predicate.body()) {
            if (!columnsRead(step, row, reads)) {
                return null;
            }
        }
        // down from the filter through the steps that share the extend's select, to the extend
        List<AppliedFunction> between = new ArrayList<>();
        ValueSpecification at = filter.parameters().get(0);
        while (at instanceof AppliedFunction call) {
            FunctionId written = windowExtend(call);
            if (written != null) {
                if (!EditionRules.filteredUnderItsWindows(edition, written)
                        || reads.contains(((ColSpec) call.parameters().get(2)).name())) {
                    return null;
                }
                ValueSpecification under = filter.withParameters(List.of(call.parameters().get(0), predicate));
                under = call.withParameters(List.of(under, call.parameters().get(1), call.parameters().get(2)));
                for (int i = between.size() - 1; i >= 0; i--) {
                    AppliedFunction step = between.get(i);
                    List<ValueSpecification> args = new ArrayList<>(step.parameters());
                    args.set(0, under);
                    under = step.withParameters(args);
                }
                return (AppliedFunction) under;
            }
            if (!sharesTheSelect(call, reads)) {
                return null;
            }
            between.add(call);
            at = call.parameters().get(0);
        }
        return null;
    }

    /** The extend function a call's written form names, where it is one aggregate column over a window: three
     *  arguments, the third one aggregate column ({@code ~s:map:reduce}, not an array of them). */
    private static @Nullable FunctionId windowExtend(AppliedFunction call) {
        if (!is(call, CoreFn.EXTEND) || call.parameters().size() != 3
                || !(call.parameters().get(2) instanceof ColSpec agg)
                || agg.function1() == null || agg.function2() == null) {
            return null;
        }
        return FunctionId.of(com.legend.builtin.Pure.EXTEND__RELATION_1__WINDOW_1__AGG_COL_SPEC_1);
    }

    /** Whether {@code call} is a step that keeps its source's rows in its source's select, as legend-engine writes it
     *  after the extend: a plain extend (no window, no aggregate) adding none of the columns the filter reads, or a
     *  select of columns keeping every one of them. */
    private static boolean sharesTheSelect(AppliedFunction call, Set<String> reads) {
        if (call.parameters().size() != 2) {
            return false;
        }
        List<ColSpec> cols = call.parameters().get(1) instanceof ColSpecArray a ? a.colSpecs()
                : call.parameters().get(1) instanceof ColSpec c ? List.of(c) : null;
        if (cols == null) {
            return false;
        }
        if (is(call, CoreFn.EXTEND)) {
            return cols.stream().allMatch(c -> c.function1() != null && c.function2() == null
                    && !reads.contains(c.name()));
        }
        if (is(call, CoreFn.SELECT)) {
            Set<String> kept = new HashSet<>();
            for (ColSpec c : cols) {
                if (c.function1() != null || c.function2() != null) {
                    return false;
                }
                kept.add(c.name());
            }
            return kept.containsAll(reads);
        }
        return false;
    }

    private static boolean is(AppliedFunction call, CoreFn form) {
        return com.legend.compiler.ResolvedNames.form(call).map(f -> f == form).orElse(false);
    }

    /** Whether {@code e} reads the row {@code row} only as {@code $row.c}, each column {@code c} added to
     *  {@code reads}. */
    private static boolean columnsRead(ValueSpecification e, String row, Set<String> reads) {
        if (e instanceof AppliedProperty p && p.receiver() instanceof Variable v && v.name().equals(row)) {
            reads.add(p.property());
            return true;
        }
        if (e instanceof Variable v) {
            return !v.name().equals(row);
        }
        for (ValueSpecification child : e.children()) {
            if (!columnsRead(child, row, reads)) {
                return false;
            }
        }
        return true;
    }
}
