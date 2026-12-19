package com.legend.lowering;

import com.legend.builtin.Pure;
import com.legend.compiler.element.TypedFunction;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlSelect;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
/**
 * Window-native dispatch: the RESOLVED overload of a window-column body
 * ({@code $p->lag($r)}, {@code rank($p, $w, $r)}) &rarr; its SQL window
 * function and position kind. Identity-keyed like {@link Scalars};
 * unregistered = loud error. The kind decides the {@code SqlAgg} branch:
 * RANKING functions take no column argument; VALUE functions take the column
 * the wrapping property access names.
 */
final class Windows {

    enum Kind { RANKING, VALUE }

    record WindowFn(com.legend.sql.SqlAgg.Fn sqlName, Kind kind) {

        /**
         * Whether it reads its window's frame: an aggregate's and FIRST_VALUE's, LAST_VALUE's and NTH_VALUE's do; a
         * ranking's and LAG's and LEAD's read the whole partition (SQL's, and Pure's: {@code $p->lag($r)} is the
         * partition's), so a frame given them is no part of them and is never written -- SAP IQ and H2 refuse one
         * (2026-10-27, the DataCube library review: a Dickey-Fuller's lag over its framed window).
         */
        boolean readsFrame() {
            return kind == Kind.VALUE && sqlName != com.legend.sql.SqlAgg.Fn.LAG && sqlName != com.legend.sql.SqlAgg.Fn.LEAD;
        }
    }

    private static final com.legend.base.Sealed.SealedMap<com.legend.model.FunctionId, WindowFn> FNS =
            com.legend.base.Sealed.map(new HashMap<>());

    private Windows() {
    }

    private static void family(com.legend.sql.SqlAgg.Fn sqlName, Kind kind, java.util.List<com.legend.model.FunctionId> ids) {
        for (com.legend.model.FunctionId f : ids) {
            FNS.put(f, new WindowFn(sqlName, kind));
        }
    }

    /** SQL reducer names for the 4-arg colToAgg window aggregates. */
    private static final com.legend.base.Sealed.SealedMap<com.legend.model.FunctionId, com.legend.sql.SqlAgg.Fn> AGGREGATES =
            com.legend.base.Sealed.map(new HashMap<>());

    /** The signature keys of the window functions — CLAIMS, kind WINDOW_FN
     *  ({@link com.legend.builtin.Claims}). */
    static java.util.Set<com.legend.model.FunctionId> fnKeys() {
        return java.util.Collections.unmodifiableSet(FNS.keySet());
    }

    /** The signature keys of the window-only aggregates — CLAIMS, kind WINDOW_AGG. */
    static java.util.Set<com.legend.model.FunctionId> aggregateKeys() {
        return java.util.Collections.unmodifiableSet(AGGREGATES.keySet());
    }

    static {
        family(com.legend.sql.SqlAgg.Fn.ROW_NUMBER, Kind.RANKING, Pure.AT_RELATION_ROW_NUMBER);
        family(com.legend.sql.SqlAgg.Fn.RANK, Kind.RANKING, Pure.AT_RELATION_RANK);
        family(com.legend.sql.SqlAgg.Fn.DENSE_RANK, Kind.RANKING, Pure.AT_RELATION_DENSE_RANK);
        family(com.legend.sql.SqlAgg.Fn.PERCENT_RANK, Kind.RANKING, Pure.AT_RELATION_PERCENT_RANK);
        family(com.legend.sql.SqlAgg.Fn.CUME_DIST, Kind.RANKING, Pure.AT_RELATION_CUMULATIVE_DISTRIBUTION);
        family(com.legend.sql.SqlAgg.Fn.NTILE, Kind.RANKING, Pure.AT_RELATION_NTILE);
        family(com.legend.sql.SqlAgg.Fn.LAG, Kind.VALUE, Pure.AT_RELATION_LAG);
        family(com.legend.sql.SqlAgg.Fn.LEAD, Kind.VALUE, Pure.AT_RELATION_LEAD);
        family(com.legend.sql.SqlAgg.Fn.FIRST_VALUE, Kind.VALUE, com.legend.model.FunctionId.all(Pure.AT_RELATION_FIRST, Pure.AT_COLLECTION_FIRST));
        family(com.legend.sql.SqlAgg.Fn.LAST_VALUE, Kind.VALUE, com.legend.model.FunctionId.all(Pure.AT_RELATION_LAST, Pure.AT_COLLECTION_LAST));
        family(com.legend.sql.SqlAgg.Fn.NTH_VALUE, Kind.VALUE, Pure.AT_RELATION_NTH);
        // variance/stdDev window forms exist ONLY in the _Window-bearing
        // overload — the reducer overloads of the same names must stay out.
        windowOnly(com.legend.sql.SqlAgg.Fn.VARIANCE, Kind.VALUE, com.legend.model.FunctionId.ofAll());
        windowOnly(com.legend.sql.SqlAgg.Fn.STDDEV, Kind.VALUE, com.legend.model.FunctionId.ofAll());
        // The 4-arg colToAgg window AGGREGATES — real pure has exactly these
        // (average, stdDevPopulation; everything else windows via the
        // agg-col spelling). Keyed by the _Window-bearing overload only —
        // the REDUCER overloads of the same names are Aggregates' domain.
        aggregate(com.legend.sql.SqlAgg.Fn.AVG, com.legend.model.FunctionId.ofAll(Pure.AVERAGE__RELATION_1__WINDOW_1__T_1__COL_SPEC_1));
        aggregate(com.legend.sql.SqlAgg.Fn.STDDEV_POP, com.legend.model.FunctionId.ofAll(Pure.STD_DEV_POPULATION__RELATION_1__WINDOW_1__T_1__COL_SPEC_1));
    }

    /** Real pure's window-frame class — overload selection is by this
     * EXACT parameter FQN (audit 15: was a contains("_Window") key probe). */
    private static final String WINDOW_CLASS =
            "meta::pure::functions::relation::_Window";

    /** The overloads that take real pure's window-frame class — listed, never
     *  probed by a parameter FQN (audit 15's key probe retired with the name). */
    private static void windowOnly(com.legend.sql.SqlAgg.Fn sqlName, Kind kind, java.util.List<com.legend.model.FunctionId> ids) {
        for (com.legend.model.FunctionId key : ids) {
            FNS.put(key, new WindowFn(sqlName, kind));
        }
    }

    private static void aggregate(com.legend.sql.SqlAgg.Fn sqlName, java.util.List<com.legend.model.FunctionId> ids) {
        for (com.legend.model.FunctionId key : ids) {
            AGGREGATES.put(key, sqlName);
        }
    }

    /** An exponential moving average where its values have no order: a group's, or a window's with none. */
    static com.legend.error.ModelException unordered() {
        return new com.legend.error.ModelException(com.legend.error.LegendCompileException.Phase.LOWER,
                "ema folds its values in their order, and these have none: an exponential moving average is a"
                        + " window's, ordered (over(~partition, ~key->ascending(), rows(unbounded(), 0)))");
    }

    /** Whether {@code e} holds an exponential moving average outside any window. */
    static boolean holdsEma(SqlExpr e) {
        if (e instanceof SqlAgg.Reducer r && r.fn() == SqlAgg.Fn.EMA) {
            return true;
        }
        if (e instanceof SqlExpr.WindowCall) {
            return false;
        }
        for (SqlExpr c : e.children()) {
            if (holdsEma(c)) {
                return true;
            }
        }
        return false;
    }

    /** The SQL reducer for a 4-arg window-aggregate callee, or null. */
    static com.legend.sql.SqlAgg.@com.legend.base.Nullable Fn aggregate(TypedFunction callee) {
        com.legend.sql.SqlAgg.Fn fn = AGGREGATES.get(callee.id());
        if (fn != null) {
            com.legend.builtin.DecisionProbe.pick(callee.definition(), "WINDOW_AGGREGATE");
        }
        return fn;
    }

    /** The window fn for a resolved overload, or null when it is not a window native. */
    static @com.legend.base.Nullable WindowFn lookup(TypedFunction callee) {
        WindowFn fn = FNS.get(callee.id());
        if (fn != null) {
            com.legend.builtin.DecisionProbe.pick(callee.definition(), "WINDOW");
        }
        return fn;
    }
    /**
     * Window position accepts COMPOSED aggregates (wavg = SUM(v*w)/SUM(w),
     * hashCode = HASH(LIST(x))): every bare reducer inside the value
     * expression gets the SAME window spec.
     *
     * <p>The walk is the one structural contract, {@link SqlExpr#children()} and {@link SqlExpr#withChildren}, so a
     * reducer is reached in every carrier that can hold one: a list's elements, a membership's needle and list, a
     * list's reduction, a compacted list, a checked value, a lambda's body. Until 2026-12-19 the walk kept its own list
     * of carriers and took a membership, a list's reduction, a compacted list and a checked value for leaves, "no
     * reducer can hide below": {@code [$y->sum(), 100]->contains(300)} over a window left its sum bare, one row on
     * SQLite and a binder error on DuckDB, on main as on PR #362 (its third round). A lambda's body was a leaf too,
     * "over its own parameters", but a list function may read its list again there: removeDuplicates keeps each
     * value's first place by its position in the list ({@code EqForm.firstOfEach}), and that copy's sum was left bare,
     * a binder error on DuckDB (PR #362's third audit, S1). A reducer in a lambda's body reads the select's rows, as
     * every reducer does, and is the window's. What the walk does not enter: a subquery, which owns its scope (the
     * contract does not descend into one); a call already windowed, which keeps its spec.
     */
    static SqlExpr windowize(SqlExpr e, List<SqlExpr> partitionBy,
            List<SqlSelect.SortKey> orderBy,
            SqlExpr.WindowCall.@com.legend.base.Nullable Frame frame) {
        if (e instanceof SqlAgg.Reducer r) {
            if (r.fn() == SqlAgg.Fn.EMA && orderBy.isEmpty()) {
                throw unordered();
            }
            return new SqlExpr.WindowCall(r, partitionBy, orderBy, frame);
        }
        if (e instanceof SqlExpr.WindowCall) {
            return e;
        }
        // Ordered-set / array aggregates are not expressible as OVER()
        // window functions in this IR — bare emission would silently
        // change grouping semantics; the shape stays loud until built.
        if (e instanceof SqlExpr.OrderedListAgg) {
            throw new com.legend.error.NotImplementedException("ordered list aggregate in window position");
        }
        if (e instanceof SqlExpr.JsonArrayAgg) {
            throw new com.legend.error.NotImplementedException("json array aggregate in window position");
        }
        List<SqlExpr> children = e.children();
        List<SqlExpr> windowed = new java.util.ArrayList<>(children.size());
        boolean changed = false;
        for (SqlExpr c : children) {
            SqlExpr w = windowize(c, partitionBy, orderBy, frame);
            changed |= w != c;
            windowed.add(w);
        }
        return changed ? e.withChildren(windowed) : e;
    }


    /** The checker-classified frame, mapped 1:1 to the SQL IR shape.
     * LITERAL bound validation lives HERE (moved from the checker —
     * the spec observes the error lazily at eval via assertError; a
     * bad frame still never renders). A bound still an expression after
     * inlining ({@code WindowFrame.Bound.Offset}) is the database's to
     * compute: its size lowered by {@code offsets} as any scalar, its
     * direction its shape's, its check written around the window by the
     * dialect (docs/TS_LIBRARY_DEFINES_THE_LANGUAGE_2026_10_31.md §3a). */
    static SqlExpr.WindowCall.Frame sqlFrame(
            com.legend.compiler.spec.typed.WindowFrame f,
            java.util.function.Function<com.legend.compiler.spec.typed.TypedSpec, SqlExpr> offsets) {
        Double from = numericOf(f.from());
        Double to = numericOf(f.to());
        if (from != null && to != null && from > to) {
            // its kind, lite's sentence; legend-pure's rows()/_range() assert text is the edge's (PureMessages; the P2
            // checkpoint audit's M4, 2026-11-16)
            throw new com.legend.error.ModelException(
                    com.legend.error.LegendCompileException.Phase.TYPE,
                    com.legend.error.CompileKind.WINDOW_FRAME_INVERTED, java.util.List.of());
        }
        SqlExpr.WindowCall.Frame.Bound lo = sqlBound(f.from(), offsets);
        SqlExpr.WindowCall.Frame.Bound hi = sqlBound(f.to(), offsets);
        // a computed bound's direction is its shape's: a start written after the current row with an end at or before
        // it (or an end written before it with a start at or after it) is no frame SQL can write, whatever the value
        if (lo instanceof SqlExpr.WindowCall.Frame.Bound.ComputedFollowing && !following(hi)
                || hi instanceof SqlExpr.WindowCall.Frame.Bound.ComputedPreceding && !preceding(lo)) {
            // its kind, lite's sentence; the edge keeps S170's text (PureMessages; the P2 checkpoint audit's M4)
            throw new com.legend.error.ModelException(
                    com.legend.error.LegendCompileException.Phase.TYPE,
                    com.legend.error.CompileKind.WINDOW_FRAME_COMPUTED_INVERTED, java.util.List.of());
        }
        return new SqlExpr.WindowCall.Frame(
                f.kind() == com.legend.compiler.spec.typed.WindowFrame.Kind.ROWS
                        ? SqlExpr.WindowCall.Frame.Kind.ROWS
                        : SqlExpr.WindowCall.Frame.Kind.RANGE,
                lo, hi);
    }

    /** Whether {@code b} lies after the current row. */
    private static boolean following(SqlExpr.WindowCall.Frame.Bound b) {
        return b instanceof SqlExpr.WindowCall.Frame.Bound.Following
                || b instanceof SqlExpr.WindowCall.Frame.Bound.ComputedFollowing
                || b instanceof SqlExpr.WindowCall.Frame.Bound.UnboundedFollowing
                || b instanceof SqlExpr.WindowCall.Frame.Bound.IntervalFollowing;
    }

    /** Whether {@code b} lies before the current row. */
    private static boolean preceding(SqlExpr.WindowCall.Frame.Bound b) {
        return b instanceof SqlExpr.WindowCall.Frame.Bound.Preceding
                || b instanceof SqlExpr.WindowCall.Frame.Bound.ComputedPreceding
                || b instanceof SqlExpr.WindowCall.Frame.Bound.UnboundedPreceding
                || b instanceof SqlExpr.WindowCall.Frame.Bound.IntervalPreceding;
    }

    /** The bound's SIGNED numeric offset (Preceding negative,
     * Following positive, CurrentRow zero); null = unbounded. */
    static @com.legend.base.Nullable Double numericOf(
            com.legend.compiler.spec.typed.WindowFrame.Bound b) {
        return switch (b) {
            case com.legend.compiler.spec.typed.WindowFrame.Bound
                    .Preceding p -> -Math.abs(p.n().doubleValue());
            case com.legend.compiler.spec.typed.WindowFrame.Bound
                    .Following fo -> Math.abs(fo.n().doubleValue());
            case com.legend.compiler.spec.typed.WindowFrame.Bound
                    .CurrentRow ignored -> 0.0;
            default -> null;
        };
    }

    static SqlExpr.WindowCall.Frame.Bound sqlBound(
            com.legend.compiler.spec.typed.WindowFrame.Bound b,
            java.util.function.Function<com.legend.compiler.spec.typed.TypedSpec, SqlExpr> offsets) {
        return switch (b) {
            case com.legend.compiler.spec.typed.WindowFrame.Bound.Offset o -> o.preceding()
                    ? new SqlExpr.WindowCall.Frame.Bound.ComputedPreceding(offsets.apply(o.magnitude()))
                    : new SqlExpr.WindowCall.Frame.Bound.ComputedFollowing(offsets.apply(o.magnitude()));
            case com.legend.compiler.spec.typed.WindowFrame.Bound.UnboundedPreceding ignored ->
                    new SqlExpr.WindowCall.Frame.Bound.UnboundedPreceding();
            case com.legend.compiler.spec.typed.WindowFrame.Bound.Preceding p ->
                    SqlExpr.WindowCall.Frame.Bound.Preceding.of(p.n());
            case com.legend.compiler.spec.typed.WindowFrame.Bound.CurrentRow ignored ->
                    new SqlExpr.WindowCall.Frame.Bound.CurrentRow();
            case com.legend.compiler.spec.typed.WindowFrame.Bound.Following fo ->
                    SqlExpr.WindowCall.Frame.Bound.Following.of(fo.n());
            case com.legend.compiler.spec.typed.WindowFrame.Bound.UnboundedFollowing ignored ->
                    new SqlExpr.WindowCall.Frame.Bound.UnboundedFollowing();
            case com.legend.compiler.spec.typed.WindowFrame.Bound.IntervalPreceding ip ->
                    new SqlExpr.WindowCall.Frame.Bound.IntervalPreceding(ip.n(), ip.unit());
            case com.legend.compiler.spec.typed.WindowFrame.Bound.IntervalFollowing ifo ->
                    new SqlExpr.WindowCall.Frame.Bound.IntervalFollowing(ifo.n(), ifo.unit());
        };
    }

    // the registry is a constant of the process from here on (2026-11-09, base.Sealed: a write after this is refused)
    static {
        FNS.seal();
        AGGREGATES.seal();
    }
}
