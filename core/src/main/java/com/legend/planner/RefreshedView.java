// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.compiler.element.ModelContext;
import com.legend.cache.Hash;
import com.legend.lowering.EqSame;
import com.legend.model.DataProductDefinition;
import com.legend.model.IngestDefinition;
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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * WHEN EACH ACCESS POINT OF A PRODUCT WAS REFRESHED, AND WHAT IS BEHIND IT OF OTHER TEAMS, as two views beside them that
 * whoever uses the product may be given (docs/designs/2026-12-29-teams-use-each-others-models.md, "The graph"). {@link
 * #REFRESHED} has a row for each access point of the product and no other: its {@code number}, the sum of the last batch of each
 * dataset it reads itself and of the number of each other team's access point it does, and the {@code digest} of its logic,
 * with that of theirs. Whoever read it is behind where either is another. {@link #BEHIND} has a row for each other team's access
 * point behind one. Neither names an ingest or a table.
 */
final class RefreshedView {

    static final String REFRESHED = "refreshed";
    static final String BEHIND = "refreshed_from";

    static final Map<String, SqlType> OF_ITSELF = columns("access_point", "number", "refreshed_at", "digest");
    static final Map<String, SqlType> OF_OTHERS = columns("access_point", "reads", "direct", "number", "digest", "read_at");

    private RefreshedView() {
    }

    private static Map<String, SqlType> columns(String... names) {
        Map<String, SqlType> all = new LinkedHashMap<>();
        for (String name : names) {
            all.put(name, switch (name) {
                case "direct" -> SqlType.Scalar.BOOLEAN;
                case "number" -> SqlType.Scalar.BIGINT;
                case "refreshed_at", "read_at" -> SqlType.Scalar.TIMESTAMP;
                default -> SqlType.Scalar.VARCHAR;
            });
        }
        return all;
    }

    /** Those of {@code product}, whose access points are deployed as {@code made} in {@code schema}; {@code elsewhere}: the
     *  schema of another team's product. */
    static List<DeployedViews.Made> of(ModelContext ctx, String deployment, SqlDialect dialect, DataProductDefinition product,
            String schema, List<DeployedViews.Made> made, UnaryOperator<String> elsewhere) {
        List<SqlQuery> own = new ArrayList<>();
        List<SqlQuery> others = new ArrayList<>();
        for (DeployedViews.Made its : made) {
            DataProducts.Read read = product.dataProduct().accessPointGroups().stream().flatMap(g -> g.accessPoints().stream())
                    .filter(ap -> its.path().equals(product.qualifiedName() + "." + ap.id())).map(ap -> DataProducts.whole(ctx,
                            deployment, product, ap)).findFirst().orElseThrow();
            own.add(itself(ctx, deployment, dialect, its, read, elsewhere));
            for (String other : read.products()) {
                others.add(direct(its.path(), other, elsewhere));
                others.add(behind(its.path(), other, elsewhere));
            }
            for (IngestDefinition.View view : views(ctx, deployment, read)) {
                HistoryPlanner.Recorded in = HistoryPlanner.recorded(ctx, deployment, new DataProducts.Dataset(view.ingest()
                        .qualifiedName(), view.dataset().name()));
                for (String other : DataProducts.whole(ctx, deployment, view).products()) {
                    others.add(kept(its.path(), other, in));
                    others.add(beyond(its.path(), other, elsewhere));
                }
            }
        }
        if (others.isEmpty()) {
            others.add(row(OF_OTHERS, new SqlSource.Dual(), new SqlExpr.BoolLit(false), OF_OTHERS.keySet().stream().<SqlExpr>map(
                    c -> new SqlExpr.NullLit()).toList()));
        }
        return List.of(view(product, schema, REFRESHED, "When each access point was refreshed last", OF_ITSELF, own), view(product,
                schema, BEHIND, "What each access point reads of other teams, and what is behind that", OF_OTHERS, others));
    }

    /** The materialized views that {@code read} stands on, and those they do. */
    static Collection<IngestDefinition.View> views(ModelContext ctx, String deployment, DataProducts.Read read) {
        Map<String, IngestDefinition.View> all = new LinkedHashMap<>();
        List<DataProducts.Dataset> next = new ArrayList<>(read.datasets());
        while (!next.isEmpty()) {
            DataProducts.Dataset dataset = next.removeFirst();
            IngestDefinition.View view = ctx.findIngestView(dataset.ingest(), dataset.name()).orElse(null);
            if (view != null && all.putIfAbsent(view.name(), view) == null) {
                next.addAll(DataProducts.whole(ctx, deployment, view).datasets());
            }
        }
        return all.values();
    }

    /** The row that says which state of {@code other} the last batch of a view behind {@code path} is of. */
    private static SqlQuery kept(String path, String other, HistoryPlanner.Recorded in) {
        SqlSelect last = InSteps.select(InSteps.read(in.records(), "m"), InSteps.is("table_name", in.name()), List.of(
                InSteps.value("n", SqlType.Scalar.BIGINT, InSteps.recordedOther(other, "number", SqlType.Scalar.BIGINT)),
                InSteps.value("d", SqlType.Scalar.VARCHAR, InSteps.recordedOther(other, "digest", SqlType.Scalar.VARCHAR)),
                InSteps.value("at", SqlType.Scalar.TIMESTAMP, InSteps.column("m", "batch_end_ts_utc")))).withOrderBy(List.of(
                        SqlSelect.SortKey.desc(InSteps.column("m", "table_batch_id")))).withLimit(1L);
        return row(OF_OTHERS, new SqlSource.Subselect(last, "r", null), SqlExpr.Call.of(SqlFn.IS_NOT_NULL, InSteps.inner("r",
                "n")), List.of(InSteps.text(path), InSteps.text(other), new SqlExpr.BoolLit(true), InSteps.inner("r", "n"),
                        InSteps.inner("r", "d"), InSteps.inner("r", "at")));
    }

    /** The rows of what {@code other}'s team says is behind that now, of which {@code path}'s kept rows do not say the state. */
    private static SqlQuery beyond(String path, String other, UnaryOperator<String> elsewhere) {
        return row(OF_OTHERS, theirs(other, BEHIND, elsewhere), named(other), List.of(InSteps.text(path), InSteps.column("o",
                "reads"), new SqlExpr.BoolLit(false), new SqlExpr.NullLit(), new SqlExpr.NullLit(), new SqlExpr.NullLit()));
    }

    private static DeployedViews.Made view(DataProductDefinition product, String schema, String name, String says,
            Map<String, SqlType> columns, List<SqlQuery> rows) {
        String path = product.qualifiedName() + "." + name;
        return new DeployedViews.Made(path, new SqlDdl.CreateView(schema, name, List.copyOf(columns.keySet()), DeployedViews
                .comment(says, path), rows.size() == 1 ? rows.getFirst() : SqlUnion.ofBranches(rows, true), List.of()));
    }

    private static SqlQuery itself(ModelContext ctx, String deployment, SqlDialect dialect, DeployedViews.Made its,
            DataProducts.Read read, UnaryOperator<String> elsewhere) {
        List<SqlQuery> of = new ArrayList<>();
        for (DataProducts.Dataset dataset : read.datasets()) {
            HistoryPlanner.Recorded in = HistoryPlanner.recorded(ctx, deployment, dataset);
            of.add(InSteps.select(InSteps.read(in.records(), "m"), InSteps.is("table_name", in.name()), List.of(
                    InSteps.value("n", SqlType.Scalar.BIGINT, reduced(SqlAgg.Fn.MAX, InSteps.column("m", "table_batch_id"))),
                    InSteps.value("at", SqlType.Scalar.TIMESTAMP, reduced(SqlAgg.Fn.MAX, InSteps.column("m",
                            "batch_end_ts_utc"))))));
        }
        for (String other : read.products()) {
            of.add(InSteps.select(theirs(other, REFRESHED, elsewhere), named(other), List.of(InSteps.value("n", SqlType.Scalar.BIGINT,
                    InSteps.column("o", "number")), InSteps.value("at", SqlType.Scalar.TIMESTAMP, InSteps.column("o",
                            "refreshed_at")))));
        }
        SqlSource all = of.isEmpty() ? new SqlSource.Dual() : new SqlSource.Subselect(of.size() == 1 ? of.getFirst()
                : SqlUnion.ofBranches(of, true), "r", null);
        SqlExpr number = of.isEmpty() ? new SqlExpr.IntLit(0) : SqlExpr.Call.of(SqlFn.COALESCE, reduced(SqlAgg.Fn.SUM,
                InSteps.inner("r", "n")), new SqlExpr.IntLit(0));
        List<SqlExpr> logic = new ArrayList<>(List.of(InSteps.text(Hash.ofUtf8(dialect.ofAFunction().renderStatement(its.text()
                .body()).sql()).hex())));
        // what theirs works out is this one's logic too, and its own text does not say it
        read.products().forEach(other -> logic.add(new SqlExpr.ScalarSubquery(InSteps.select(theirs(other, REFRESHED, elsewhere),
                named(other), List.of(InSteps.value("digest", SqlType.Scalar.VARCHAR, InSteps.column("o", "digest")))))));
        return row(OF_ITSELF, all, null, List.of(InSteps.text(its.path()), number, of.isEmpty() ? new SqlExpr.NullLit()
                : reduced(SqlAgg.Fn.MAX, InSteps.inner("r", "at")), logic.size() == 1 ? logic.getFirst() : SqlExpr.Call.of(
                        SqlFn.SHA256, SqlExpr.Call.of(SqlFn.CONCAT, logic.toArray(SqlExpr[]::new)))));
    }

    /** The row that says that {@code path} reads {@code other}: whenever it is asked itself, so at no time of its own. */
    private static SqlQuery direct(String path, String other, UnaryOperator<String> elsewhere) {
        return row(OF_OTHERS, theirs(other, REFRESHED, elsewhere), named(other), List.of(InSteps.text(path), InSteps.text(other),
                new SqlExpr.BoolLit(true), InSteps.column("o", "number"), InSteps.column("o", "digest"), new SqlExpr.NullLit()));
    }

    /** The rows of what {@code other}'s team says is behind that. */
    private static SqlQuery behind(String path, String other, UnaryOperator<String> elsewhere) {
        return row(OF_OTHERS, theirs(other, BEHIND, elsewhere), named(other), List.of(InSteps.text(path), InSteps.column("o",
                "reads"), new SqlExpr.BoolLit(false), InSteps.column("o", "number"), InSteps.column("o", "digest"),
                InSteps.column("o", "read_at")));
    }

    private static SqlSource theirs(String accessPoint, String view, UnaryOperator<String> elsewhere) {
        return new SqlSource.Table(elsewhere.apply(accessPoint.substring(0, accessPoint.lastIndexOf('.'))) + "." + view, "o",
                List.of(), false, Map.of(), NameQuoting.BARE);
    }

    private static SqlExpr named(String accessPoint) {
        return EqSame.ofThePlansOwn(InSteps.column("o", "access_point"), InSteps.text(accessPoint));
    }

    private static SqlSelect row(Map<String, SqlType> columns, SqlSource from, @com.legend.base.Nullable SqlExpr where, List<SqlExpr> values) {
        List<SqlSelect.Projection> row = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, SqlType> column : columns.entrySet()) {
            row.add(InSteps.value(column.getKey(), column.getValue(), new SqlExpr.Cast(values.get(i++), column.getValue(),
                    SqlExpr.Reason.CARRIER)));
        }
        return InSteps.select(from, where, row);
    }

    private static SqlExpr reduced(SqlAgg.Fn by, SqlExpr of) {
        return new SqlAgg.Reducer(by, List.of(of), false, List.of());
    }
}
