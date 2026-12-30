// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.AccessPointReads;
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
import com.legend.sql.SqlRewriter;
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
import java.util.stream.Stream;

/**
 * WHICH STATE EACH ACCESS POINT OF A PRODUCT IS IN, AND WHAT IT STANDS ON OF OTHER TEAMS
 * (docs/designs/2026-12-29-teams-use-each-others-models.md, "The graph"). Beside each access point a view of its name and
 * {@link #STATE}: a row for itself, its {@code number} the sum of the last batch that changed a row of each dataset it reads itself and of the number
 * of each other team's access point it does, and the {@code digest} of its logic, with that of theirs; and a row for each
 * other team's access point behind it. Whoever read it is behind where either is another. One view each, and not one a
 * product: two teams may read each other, and no two access points do. {@link #REFRESHED} and {@link #BEHIND} say the same
 * of the whole product, for people. None names an ingest or a table.
 */
final class RefreshedView {

    static final String STATE = AccessPointReads.STATE;
    static final String REFRESHED = "refreshed";
    static final String BEHIND = "refreshed_from";

    /** {@code direct}: whether the access point reads that one itself; null of its own row. */
    static final List<Column> OF_ONE = List.of(new Column("access_point", SqlType.Scalar.VARCHAR), new Column("direct",
            SqlType.Scalar.BOOLEAN), new Column("number", SqlType.Scalar.BIGINT), new Column("digest", SqlType.Scalar.VARCHAR),
            new Column("refreshed_at", SqlType.Scalar.TIMESTAMP));

    record Column(String name, SqlType type) {
    }

    private RefreshedView() {
    }

    /** Those of {@code product}, whose access points are deployed as {@code made} in {@code schema}; {@code elsewhere}: the
     *  schema of another team's product; {@code none}: why there is none beside an access point, by its name. */
    static List<DeployedViews.Made> of(ModelContext ctx, String deployment, SqlDialect dialect, DataProductDefinition product,
            String schema, List<DeployedViews.Made> made, UnaryOperator<String> elsewhere, Map<String, String> none) {
        List<DeployedViews.Made> all = new ArrayList<>();
        List<SqlQuery> own = new ArrayList<>();
        List<SqlQuery> others = new ArrayList<>();
        for (DeployedViews.Made its : made) {
            String id = its.path().substring(its.path().lastIndexOf('.') + 1);
            DataProducts.Read read = product.dataProduct().accessPointGroups().stream().flatMap(g -> g.accessPoints().stream())
                    .filter(ap -> ap.id().equals(id)).map(ap -> DataProducts.whole(ctx, deployment, product, ap)).findFirst()
                    .orElseThrow();
            List<SqlQuery> rows = new ArrayList<>();
            rows.add(itself(ctx, deployment, dialect, its, read, elsewhere));
            for (String other : read.products()) {
                rows.add(direct(other, elsewhere));
                rows.add(behind(other, elsewhere));
            }
            for (IngestDefinition.View view : views(ctx, deployment, read)) {
                HistoryPlanner.Recorded in = HistoryPlanner.recorded(ctx, deployment, new DataProducts.Dataset(view.ingest()
                        .qualifiedName(), view.dataset().name()));
                for (String other : DataProducts.whole(ctx, deployment, view).products()) {
                    rows.add(kept(other, in));
                    rows.add(beyond(other, elsewhere));
                }
            }
            SqlQuery state = rows.size() == 1 ? rows.getFirst() : SqlUnion.ofBranches(rows, true);
            if (!none.containsKey(id)) {
                all.add(view(product, schema, id + STATE, "When " + id + " was refreshed last, and what it stands on", OF_ONE.stream()
                        .map(Column::name).toList(), state, false));
            }
            // not by the view just made: a database that asks of each before it makes any would find that one missing
            SqlSource said = new SqlSource.Subselect(state, "o", null);
            SqlExpr path = new SqlExpr.Cast(InSteps.text(its.path()), SqlType.Scalar.VARCHAR, SqlExpr.Reason.CARRIER);
            own.add(InSteps.select(said, itsOwn(true), List.of(InSteps.value("access_point", SqlType.Scalar.VARCHAR, path), of("number"),
                    of("refreshed_at"), of("digest"))));
            others.add(InSteps.select(said, itsOwn(false), List.of(InSteps.value("access_point", SqlType.Scalar.VARCHAR, path),
                    named("reads", "access_point"), of("direct"), of("number"), of("digest"), named("read_at", "refreshed_at"))));
        }
        all.add(view(product, schema, REFRESHED, "When each access point was refreshed last", List.of("access_point", "number",
                "refreshed_at", "digest"), own.size() == 1 ? own.getFirst() : SqlUnion.ofBranches(own, true), true));
        all.add(view(product, schema, BEHIND, "What each access point reads of other teams, and what is behind that", List.of(
                "access_point", "reads", "direct", "number", "digest", "read_at"), others.size() == 1 ? others.getFirst()
                        : SqlUnion.ofBranches(others, true), true));
        return all;
    }

    /** Whether a row {@code o} is its access point's own, or of one behind it. */
    static final SqlExpr ITSELF = SqlExpr.Call.of(SqlFn.IS_NULL, InSteps.column("o", "direct"));
    static final SqlExpr ANOTHER = SqlExpr.Call.of(SqlFn.IS_NOT_NULL, InSteps.column("o", "direct"));

    /** {@link #ITSELF}, or not, of a row {@code o} of the query that a state view is. */
    private static SqlExpr itsOwn(boolean own) {
        return SqlExpr.Call.of(own ? SqlFn.IS_NULL : SqlFn.IS_NOT_NULL, InSteps.inner("o", "direct"));
    }

    static SqlType typeOf(String column) {
        return OF_ONE.stream().filter(c -> c.name().equals(column)).findFirst().orElseThrow().type();
    }

    private static SqlSelect.Projection of(String column) {
        return named(column, column);
    }

    private static SqlSelect.Projection named(String as, String column) {
        return InSteps.value(as, typeOf(column), InSteps.inner("o", column));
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

    /** The row that says which state of {@code other} the last batch of a view is of: of none where no batch read it yet. */
    private static SqlQuery kept(String other, HistoryPlanner.Recorded in) {
        SqlSelect last = InSteps.select(InSteps.read(in.records(), "m"), InSteps.is("table_name", in.name()), List.of(
                InSteps.value("n", SqlType.Scalar.BIGINT, InSteps.recordedOther(other, "number", SqlType.Scalar.BIGINT)),
                InSteps.value("d", SqlType.Scalar.VARCHAR, InSteps.recordedOther(other, "digest", SqlType.Scalar.VARCHAR)),
                InSteps.value("at", SqlType.Scalar.TIMESTAMP, InSteps.column("m", "batch_end_ts_utc")))).withOrderBy(List.of(
                        SqlSelect.SortKey.desc(InSteps.column("m", "table_batch_id")))).withLimit(1L);
        SqlSource one = new SqlSource.Subselect(InSteps.select(new SqlSource.Dual(), null, List.of(InSteps.one())), "e", null);
        return row(new SqlSource.Join(one, new SqlSource.Subselect(last, "r", null), SqlSource.Join.Kind.LEFT, new SqlExpr.BoolLit(
                true)), null, List.of(InSteps.text(other), new SqlExpr.BoolLit(true), InSteps.inner("r", "n"), InSteps.inner("r", "d"),
                        new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.IS_NOT_NULL, InSteps.inner("r", "n")),
                                InSteps.inner("r", "at"))), null, SqlExpr.Reason.CARRIER)));
    }

    /** The rows of what {@code other}'s team says is behind that now, of which a view's kept rows do not say the state. */
    private static SqlQuery beyond(String other, UnaryOperator<String> elsewhere) {
        return row(theirs(other, elsewhere), ANOTHER, List.of(InSteps.column("o", "access_point"), new SqlExpr.BoolLit(false),
                new SqlExpr.NullLit(), new SqlExpr.NullLit(), new SqlExpr.NullLit()));
    }

    private static DeployedViews.Made view(DataProductDefinition product, String schema, String name, String says,
            List<String> columns, SqlQuery rows, boolean told) {
        String path = product.qualifiedName() + "." + name;
        return new DeployedViews.Made(path, new SqlDdl.CreateView(schema, name, columns, DeployedViews.comment(says, path), rows,
                List.of()), null, told);
    }

    private static SqlQuery itself(ModelContext ctx, String deployment, SqlDialect dialect, DeployedViews.Made its,
            DataProducts.Read read, UnaryOperator<String> elsewhere) {
        List<SqlQuery> of = new ArrayList<>();
        for (DataProducts.Dataset dataset : read.datasets()) {
            HistoryPlanner.Recorded in = HistoryPlanner.recorded(ctx, deployment, dataset);
            of.add(InSteps.select(InSteps.read(in.records(), "m"), InSteps.is("table_name", in.name()), List.of(
                    InSteps.value("n", SqlType.Scalar.BIGINT, reduced(SqlAgg.Fn.MAX, reads(its.text().body(), in
                            .records()) ? InSteps.column("m", "table_batch_id") : changed())),
                    InSteps.value("at", SqlType.Scalar.TIMESTAMP, reduced(SqlAgg.Fn.MAX, InSteps.column("m",
                            "batch_end_ts_utc"))))));
        }
        for (String other : read.products()) {
            of.add(InSteps.select(theirs(other, elsewhere), ITSELF, List.of(InSteps.value("n", SqlType.Scalar.BIGINT,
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
        read.products().forEach(other -> logic.add(new SqlExpr.ScalarSubquery(InSteps.select(theirs(other, elsewhere),
                ITSELF, List.of(InSteps.value("digest", SqlType.Scalar.VARCHAR, InSteps.column("o", "digest")))))));
        return row(all, null, List.of(InSteps.text(its.path()), new SqlExpr.NullLit(), number, logic.size() == 1 ? logic.getFirst()
                : SqlExpr.Call.of(SqlFn.SHA256, SqlExpr.Call.of(SqlFn.CONCAT, logic.toArray(SqlExpr[]::new))), of.isEmpty()
                        ? new SqlExpr.NullLit() : reduced(SqlAgg.Fn.MAX, InSteps.inner("r", "at"))));
    }

    /** The row that says that {@code other} is read: whenever the access point is asked itself, so at no time of its own. */
    private static SqlQuery direct(String other, UnaryOperator<String> elsewhere) {
        return row(theirs(other, elsewhere), ITSELF, List.of(InSteps.text(other), new SqlExpr.BoolLit(true), InSteps.column("o",
                "number"), InSteps.column("o", "digest"), new SqlExpr.NullLit()));
    }

    /** The rows of what {@code other}'s team says is behind that. */
    private static SqlQuery behind(String other, UnaryOperator<String> elsewhere) {
        return row(theirs(other, elsewhere), ANOTHER, List.of(InSteps.column("o", "access_point"), new SqlExpr.BoolLit(false),
                InSteps.column("o", "number"), InSteps.column("o", "digest"), InSteps.column("o", "refreshed_at")));
    }

    private static SqlSource theirs(String accessPoint, UnaryOperator<String> elsewhere) {
        int at = accessPoint.lastIndexOf('.');
        return new SqlSource.Table(elsewhere.apply(accessPoint.substring(0, at)) + accessPoint.substring(at) + STATE, "o",
                List.of(), false, Map.of(), NameQuoting.BARE);
    }

    private static SqlSelect row(SqlSource from, @com.legend.base.Nullable SqlExpr where, List<SqlExpr> values) {
        List<SqlSelect.Projection> row = new ArrayList<>();
        int i = 0;
        for (Column column : OF_ONE) {
            row.add(InSteps.value(column.name(), column.type(), new SqlExpr.Cast(values.get(i++), column.type(),
                    SqlExpr.Reason.CARRIER)));
        }
        return InSteps.select(from, where, row);
    }

    /** The batch of the row {@code m} of a record where it changed a row, else null: one that changed none leaves whoever reads the
     *  rows where they were. */
    private static SqlExpr changed() {
        SqlExpr none = Stream.of("rowsInserted", "rowsUpdated", "rowsDeleted", "rowsTerminated").<SqlExpr>map(of -> EqSame
                .ofThePlansOwn(InSteps.statistic(of), new SqlExpr.IntLit(0))).reduce(InSteps::and).orElseThrow();
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(none, new SqlExpr.Cast(new SqlExpr.NullLit(), SqlType.Scalar.BIGINT,
                SqlExpr.Reason.CARRIER))), InSteps.column("m", "table_batch_id"), SqlExpr.Reason.OPERATOR);
    }

    /** Whether {@code text} reads {@code records} itself, which each batch adds a row to. */
    private static boolean reads(SqlQuery text, SqlDdl.CreateTable records) {
        boolean[] met = new boolean[1];
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                met[0] |= s instanceof SqlSource.Table t && t.name().substring(t.name().lastIndexOf('.') + 1).equalsIgnoreCase(
                        records.table());
                return s;
            }
        }.rewrite(text);
        return met[0];
    }

    private static SqlExpr reduced(SqlAgg.Fn by, SqlExpr of) {
        return new SqlAgg.Reducer(by, List.of(of), false, List.of());
    }
}
