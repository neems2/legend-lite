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
 * says none. A feed whose ingest has no class for them is not asked: it never says any. Lite reads no name in them. A view's
 * record keeps it as {@link #RECORDED}, beside what its refresh was given: that is of the batch, and of the rows only where
 * no feed may say. A refresh that a load set off carries that load's, whatever the other feeds hold.
 */
final class FeedsSay {

    static final String RECORDED = "rows_attributes";

    /** One that rows are worked out from. */
    sealed interface Feed {

        /** A dataset, {@code aView} or loaded, by the record of its batches, read as of the batch held for its {@code ingest}. */
        record Landed(String ingest, HistoryPlanner.Recorded in, boolean aView) implements Feed {
        }

        /** Another team's access point, as the view recorded as {@code view} read it in this refresh. */
        record Theirs(String view, String accessPoint) implements Feed {
        }
    }

    private FeedsSay() {
    }

    /** Whether the rows of {@code dataset} may say something: where its ingest names a class for what its batches say, and a view's too
     *  where something it reads may. */
    static boolean may(ModelContext ctx, String deployment, DataProducts.Dataset dataset) {
        return may(ctx, deployment, dataset, new LinkedHashSet<>());
    }

    private static boolean may(ModelContext ctx, String deployment, DataProducts.Dataset dataset, Set<DataProducts.Dataset> asked) {
        if (ctx.findIngest(dataset.ingest()).orElseThrow().ingest().batchAttributesType() != null) {
            return true;
        }
        IngestDefinition.View view = ctx.findIngestView(dataset.ingest(), dataset.name()).orElse(null);
        if (view == null || !asked.add(dataset)) {
            return false;
        }
        DataProducts.Read read = DataProducts.whole(ctx, deployment, view);
        return !read.products().isEmpty() || read.datasets().stream().anyMatch(of -> may(ctx, deployment, of, asked));
    }

    /** What the rows of the last batch of {@code in}, none after {@code upTo} where that is given, say of themselves: text, empty where
     *  they say nothing. */
    static SqlExpr last(HistoryPlanner.Recorded in, boolean aView, @Nullable SqlExpr upTo) {
        SqlExpr its = InSteps.is("table_name", in.name());
        SqlSelect last = InSteps.select(InSteps.read(in.records(), "m"), upTo == null ? its : InSteps.and(its, SqlExpr.Call.of(
                SqlFn.LESS_EQUAL, InSteps.column("m", "table_batch_id"), upTo)), List.of(InSteps.value("said", SqlType.Scalar.VARCHAR,
                        asText(document(InSteps.member("additional_metadata", aView ? RECORDED : IngestDefinition.RECORDED_ATTRIBUTES))))))
                .withOrderBy(List.of(SqlSelect.SortKey.desc(InSteps.column("m", "table_batch_id")))).withLimit(1L);
        return orNothing(new SqlExpr.ScalarSubquery(last));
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

    /** That {@code text} read; its type is said, since a text of none is taken for a value to be put in a document. */
    static SqlExpr document(SqlExpr text) {
        return new SqlExpr.Cast(new SqlExpr.Cast(text, SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER), SqlType.Scalar.JSON,
                SqlExpr.Reason.CARRIER);
    }

    /** The one text of a {@code document}, which every database compares: a member taken out of another is spelled otherwise by some. */
    static SqlExpr asText(SqlExpr document) {
        return new SqlExpr.Cast(document, SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER);
    }

    private static SqlExpr reduced(SqlAgg.Fn by, SqlExpr of) {
        return new SqlAgg.Reducer(by, List.of(of), false, List.of());
    }
}
