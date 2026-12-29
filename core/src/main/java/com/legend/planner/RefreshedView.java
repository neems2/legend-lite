// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.compiler.element.ModelContext;
import com.legend.cache.Hash;
import com.legend.lowering.EqSame;
import com.legend.model.DataProductDefinition;
import com.legend.planner.HistoryPlanner.InSteps;
import com.legend.sql.NameQuoting;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.dialect.DeployedViews;
import com.legend.sql.dialect.SqlDialect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * WHEN EACH ACCESS POINT OF A PRODUCT WAS REFRESHED, AND WHAT IT READS OF OTHER TEAMS, as a view beside them that whoever
 * uses the product may read (docs/designs/2026-12-29-teams-use-each-others-models.md, "The graph"). A row of an access point
 * itself, whose {@code reads} is empty: its {@code number}, the sum of the last batch of each dataset it reads itself and of
 * the number of each other team's access point it does, and the {@code digest} of its text. Whoever read it is behind where
 * either is another. Then a row for each other team's access point behind it. It names no ingest and no table.
 */
final class RefreshedView {

    /** Its name, and the end of its path. */
    static final String NAME = "refreshed";

    private static final Map<String, SqlType> COLUMNS = columns();

    private RefreshedView() {
    }

    private static Map<String, SqlType> columns() {
        Map<String, SqlType> all = new LinkedHashMap<>();
        all.put("access_point", SqlType.Scalar.VARCHAR);
        all.put("reads", SqlType.Scalar.VARCHAR);
        all.put("direct", SqlType.Scalar.BOOLEAN);
        all.put("number", SqlType.Scalar.BIGINT);
        all.put("refreshed_at", SqlType.Scalar.TIMESTAMP);
        all.put("digest", SqlType.Scalar.VARCHAR);
        return all;
    }

    /** The one of {@code product}, whose access points are deployed as {@code made} in {@code schema}; {@code elsewhere}:
     *  the schema of another team's product. */
    static DeployedViews.Made of(ModelContext ctx, String deployment, SqlDialect dialect, DataProductDefinition product,
            String schema, List<DeployedViews.Made> made, java.util.function.UnaryOperator<String> elsewhere) {
        List<SqlQuery> rows = new ArrayList<>();
        for (DeployedViews.Made its : made) {
            DataProducts.Read read = product.dataProduct().accessPointGroups().stream().flatMap(g -> g.accessPoints().stream())
                    .filter(ap -> its.path().equals(product.qualifiedName() + "." + ap.id())).map(ap -> DataProducts.whole(ctx,
                            deployment, product, ap)).findFirst().orElseThrow();
            rows.add(itself(ctx, deployment, dialect, its, read, elsewhere));
            for (String other : read.products()) {
                rows.add(behind(its.path(), other, true, elsewhere));
                rows.add(behind(its.path(), other, false, elsewhere));
            }
        }
        String path = product.qualifiedName() + "." + NAME;
        return new DeployedViews.Made(path, new SqlDdl.CreateView(schema, NAME, List.copyOf(COLUMNS.keySet()), DeployedViews
                .comment("When each access point was refreshed, and what it reads of other teams", path), rows.size() == 1
                        ? rows.getFirst() : SqlUnion.ofBranches(rows, true), List.of()));
    }

    private static SqlQuery itself(ModelContext ctx, String deployment, SqlDialect dialect, DeployedViews.Made its,
            DataProducts.Read read, java.util.function.UnaryOperator<String> elsewhere) {
        List<SqlQuery> of = new ArrayList<>();
        for (DataProducts.Dataset dataset : read.datasets()) {
            HistoryPlanner.Recorded in = HistoryPlanner.recorded(ctx, deployment, dataset);
            of.add(InSteps.select(InSteps.read(in.records(), "m"), InSteps.is("table_name", in.name()), List.of(
                    InSteps.value("n", SqlType.Scalar.BIGINT, reduced(SqlAgg.Fn.MAX, InSteps.column("m", "table_batch_id"))),
                    InSteps.value("at", SqlType.Scalar.TIMESTAMP, reduced(SqlAgg.Fn.MAX, InSteps.column("m",
                            "batch_end_ts_utc"))))));
        }
        for (String other : read.products()) {
            of.add(InSteps.select(theirs(other, elsewhere), itsOwn(other), List.of(InSteps.value("n", SqlType.Scalar.BIGINT,
                    InSteps.column("o", "number")), InSteps.value("at", SqlType.Scalar.TIMESTAMP, InSteps.column("o",
                            "refreshed_at")))));
        }
        SqlSource all = of.isEmpty() ? new SqlSource.Dual() : new SqlSource.Subselect(of.size() == 1 ? of.getFirst()
                : SqlUnion.ofBranches(of, true), "r", null);
        SqlExpr number = of.isEmpty() ? new SqlExpr.IntLit(0) : SqlExpr.Call.of(SqlFn.COALESCE, reduced(SqlAgg.Fn.SUM,
                InSteps.inner("r", "n")), new SqlExpr.IntLit(0));
        return row(all, null, List.of(InSteps.text(its.path()), none(SqlType.Scalar.VARCHAR), none(SqlType.Scalar.BOOLEAN),
                number, of.isEmpty() ? none(SqlType.Scalar.TIMESTAMP) : reduced(SqlAgg.Fn.MAX, InSteps.inner("r", "at")),
                InSteps.text(Hash.ofUtf8(dialect.renderStatement(its.text().body()).sql()).hex())));
    }

    /** The rows that say that {@code path} reads {@code other}, or what {@code other}'s team says is behind that. */
    private static SqlQuery behind(String path, String other, boolean direct, java.util.function.UnaryOperator<String> elsewhere) {
        return row(theirs(other, elsewhere), direct ? itsOwn(other) : InSteps.and(named(other), SqlExpr.Call.of(
                SqlFn.IS_NOT_NULL, InSteps.column("o", "reads"))), List.of(InSteps.text(path), direct ? InSteps.text(other)
                        : InSteps.column("o", "reads"), new SqlExpr.BoolLit(direct), InSteps.column("o", "number"), InSteps
                                .column("o", "refreshed_at"), InSteps.column("o", "digest")));
    }

    private static SqlSource theirs(String accessPoint, java.util.function.UnaryOperator<String> elsewhere) {
        return new SqlSource.Table(elsewhere.apply(accessPoint.substring(0, accessPoint.lastIndexOf('.'))) + "." + NAME, "o",
                List.of(), false, Map.of(), NameQuoting.BARE);
    }

    private static SqlExpr itsOwn(String accessPoint) {
        return InSteps.and(named(accessPoint), SqlExpr.Call.of(SqlFn.IS_NULL, InSteps.column("o", "reads")));
    }

    private static SqlExpr named(String accessPoint) {
        return EqSame.ofThePlansOwn(InSteps.column("o", "access_point"), InSteps.text(accessPoint));
    }

    private static SqlSelect row(SqlSource from, @com.legend.base.Nullable SqlExpr where, List<SqlExpr> values) {
        List<SqlSelect.Projection> row = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, SqlType> column : COLUMNS.entrySet()) {
            row.add(InSteps.value(column.getKey(), column.getValue(), new SqlExpr.Cast(values.get(i++), column.getValue(),
                    SqlExpr.Reason.CARRIER)));
        }
        return InSteps.select(from, where, row);
    }

    private static SqlExpr none(SqlType type) {
        return new SqlExpr.NullLit();
    }

    private static SqlExpr reduced(SqlAgg.Fn by, SqlExpr of) {
        return new SqlAgg.Reducer(by, List.of(of), false, List.of());
    }
}
