// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.base.Nullable;
import com.legend.compiler.element.ModelContext;
import com.legend.lowering.EqSame;
import com.legend.model.IngestDefinition;
import com.legend.planner.HistoryPlanner.InSteps;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * WHAT ROWS SAY OF THEMSELVES WHERE NOBODY SAID IT (docs/designs/2026-12-29-data-products-are-the-public-interface.md, rule 4):
 * the batch attributes of all that they are worked out from, where those are the same, and nothing where two differ or one
 * says none. A feed whose ingest has no class for them is not asked: it never says any. Lite reads no name in them.
 */
final class FeedsSay {

    /** One that rows are worked out from. */
    sealed interface Feed {

        /** A dataset, by the record of its batches, read as of the batch held for its {@code ingest}. */
        record Landed(String ingest, HistoryPlanner.Recorded in) implements Feed {
        }

        /** Another team's access point, as the view recorded as {@code view} read it in this refresh. */
        record Theirs(String view, String accessPoint) implements Feed {
        }
    }

    private FeedsSay() {
    }

    /** Whether a batch of {@code ingest} may say something: a load where the ingest names a class for it, a refresh where something its
     *  views read may. */
    static boolean may(ModelContext ctx, String deployment, String ingest) {
        return may(ctx, deployment, ingest, new LinkedHashSet<>());
    }

    private static boolean may(ModelContext ctx, String deployment, String ingest, Set<String> asked) {
        IngestDefinition its = ctx.findIngest(ingest).orElseThrow();
        if (its.ingest().batchAttributesType() != null) {
            return true;
        }
        return asked.add(ingest) && its.ingest().datasets().stream().filter(ctx::isView).anyMatch(d -> {
            DataProducts.Read read = DataProducts.whole(ctx, deployment, new IngestDefinition.View(its, d));
            return !read.products().isEmpty() || read.datasets().stream().anyMatch(of -> may(ctx, deployment, of.ingest(), asked));
        });
    }

    /** What the last batch of {@code in}, none after {@code upTo} where that is given, says of itself: text, empty where it says
     *  nothing. */
    static SqlExpr last(HistoryPlanner.Recorded in, @Nullable SqlExpr upTo) {
        SqlExpr its = InSteps.is("table_name", in.name());
        SqlSelect last = InSteps.select(InSteps.read(in.records(), "m"), upTo == null ? its : InSteps.and(its, SqlExpr.Call.of(
                SqlFn.LESS_EQUAL, InSteps.column("m", "table_batch_id"), upTo)), List.of(InSteps.value("said", SqlType.Scalar.VARCHAR,
                        ofABatch()))).withOrderBy(List.of(SqlSelect.SortKey.desc(InSteps.column("m", "table_batch_id")))).withLimit(1L);
        return orNothing(new SqlExpr.ScalarSubquery(last));
    }

    /** What the row {@code m} of a record says its batch said. */
    static SqlExpr ofABatch() {
        return InSteps.member("additional_metadata", IngestDefinition.RECORDED_ATTRIBUTES);
    }

    static SqlExpr orNothing(SqlExpr said) {
        return SqlExpr.Call.of(SqlFn.COALESCE, said, InSteps.text(""));
    }

    /** What each row's {@code said} says, where all say the same: text, or null. One that is null is not asked. */
    static SqlExpr agreed(SqlExpr said) {
        SqlExpr least = reduced(SqlAgg.Fn.MIN, said);
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(InSteps.and(EqSame.ofThePlansOwn(least, reduced(SqlAgg.Fn.MAX, said)),
                InSteps.not(EqSame.ofThePlansOwn(least, InSteps.text("")))), least)), null, SqlExpr.Reason.OPERATOR);
    }

    /** What all of {@code each} say, as {@link #agreed} has it. */
    static SqlExpr agreed(List<SqlExpr> each) {
        List<SqlQuery> rows = each.stream().<SqlQuery>map(said -> InSteps.select(new SqlSource.Dual(), null, List.of(InSteps.value("said",
                SqlType.Scalar.VARCHAR, said)))).toList();
        SqlSource all = new SqlSource.Subselect(rows.size() == 1 ? rows.getFirst() : SqlUnion.ofBranches(rows, true), "a", null);
        return new SqlExpr.ScalarSubquery(InSteps.select(all, null, List.of(InSteps.value("said", SqlType.Scalar.VARCHAR, agreed(InSteps
                .inner("a", "said"))))));
    }

    static SqlExpr document(SqlExpr text) {
        return new SqlExpr.Cast(text, SqlType.Scalar.JSON, SqlExpr.Reason.CARRIER);
    }

    private static SqlExpr reduced(SqlAgg.Fn by, SqlExpr of) {
        return new SqlAgg.Reducer(by, List.of(of), false, List.of());
    }
}
