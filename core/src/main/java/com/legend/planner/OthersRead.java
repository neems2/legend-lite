// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.lowering.EqSame;
import com.legend.planner.HistoryPlanner.InSteps;
import com.legend.sql.OutputCol;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlDml;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.NameQuoting;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * AN ACCESS POINT OF ANOTHER TEAM'S PRODUCT THAT A MATERIALIZED VIEW READS: which state of it the view's rows are of, by the
 * row of the product's {@link RefreshedView#REFRESHED} (docs/designs/2026-12-29-teams-use-each-others-models.md). What the
 * other team lands meanwhile is not this refresh's to hold back, so that row is read by the one statement that reads the
 * rows, and a database answers one statement of one moment. {@code schema}: what the product is deployed in.
 */
record OthersRead(String accessPoint, String deployment, String schema) {

    /** What each view of a refresh read of other teams, in a table of the session's own. */
    static final String TABLE = "__others";

    static final SqlDdl.CreateTable READ = InSteps.temporary(TABLE, List.of(
            InSteps.declared("view_name", InSteps.plain(SqlDdl.ColumnType.Kind.VARCHAR), false),
            InSteps.declared("access_point", InSteps.plain(SqlDdl.ColumnType.Kind.VARCHAR), false),
            InSteps.declared("number", InSteps.plain(SqlDdl.ColumnType.Kind.BIGINT), false),
            InSteps.declared("digest", InSteps.plain(SqlDdl.ColumnType.Kind.VARCHAR), false)));

    /** Whether a row is the function's: where it gives none, one stands for what was read all the same. */
    private static final String GIVEN = "__given";

    static OthersRead of(TypedDeployedRead read) {
        return new OthersRead(read.accessPoint(), read.deployment(), read.schema());
    }

    /** Those that {@code text} reads. */
    static List<OthersRead> of(SqlQuery text) {
        List<OthersRead> all = new ArrayList<>();
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                if (s instanceof SqlSource.Deployed d) {
                    all.add(new OthersRead(d.accessPoint(), d.deployment(), d.schema()));
                }
                return s;
            }
        }.rewrite(text);
        return all;
    }

    /** What is asked by itself before anything is made or worked out, so that a refusal is of this alone: its row is there,
     *  and may be read. */
    SqlSelect asked() {
        return InSteps.select(new SqlSource.Dual(), null, List.of(InSteps.value("refused", SqlType.Scalar.VARCHAR,
                new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.IS_NULL, now("number")), raised(
                        RaiseKind.PRODUCT_NOT_REFRESHED, accessPoint, deployment))), null, SqlExpr.Reason.RAISE))));
    }

    /** What refuses the deploy of {@code reader}, an access point that reads it, where its product says that it stands on
     *  that: no one team's model has to have the whole circle. */
    SqlSelect closes(String reader) {
        SqlExpr stands = new SqlExpr.Exists(InSteps.select(theirs(RefreshedView.BEHIND, RefreshedView.OF_OTHERS), InSteps.and(
                its("o"), EqSame.ofThePlansOwn(InSteps.column("o", "reads"), InSteps.text(reader))), List.of(InSteps.one())));
        return InSteps.select(new SqlSource.Dual(), null, List.of(InSteps.value("refused", SqlType.Scalar.VARCHAR,
                new SqlExpr.Case(List.of(new SqlExpr.Case.When(stands, raised(RaiseKind.PRODUCT_CIRCLE, reader, accessPoint))),
                        null, SqlExpr.Reason.RAISE))));
    }

    private SqlSource theirs(String view, List<RefreshedView.Column> columns) {
        return new SqlSource.Deployed(accessPoint.substring(0, accessPoint.lastIndexOf('.')) + "." + view, deployment, schema,
                view, false, List.of(), "o", columns.stream().map(c -> new OutputCol(c.name(), c.type(), true,
                        OutputCol.Origin.PHYSICAL)).toList());
    }

    /** What its team's view of it says now in {@code column}. */
    SqlExpr now(String column) {
        SqlSource theirs = theirs(RefreshedView.REFRESHED, RefreshedView.OF_ITSELF);
        return new SqlExpr.ScalarSubquery(InSteps.select(theirs, EqSame.ofThePlansOwn(InSteps.column("o", "access_point"),
                InSteps.text(accessPoint)), List.of(InSteps.value(column, typeOf(column), InSteps.column("o", column)))));
    }

    /** {@code rows}, whose columns are {@code own}, each with what its {@code others} say then: {@link #beside}'s columns
     *  after its own. */
    static SqlQuery staged(SqlQuery rows, List<SqlDdl.Column> own, List<OthersRead> others) {
        List<SqlSelect.Projection> said = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            said.add(InSteps.value(number(i), SqlType.Scalar.BIGINT, others.get(i).now("number")));
            said.add(InSteps.value(digest(i), SqlType.Scalar.VARCHAR, others.get(i).now("digest")));
        }
        List<SqlSelect.Projection> all = new ArrayList<>();
        List<OutputCol> given = rows.outputs();
        for (int i = 0; i < own.size(); i++) {
            all.add(InSteps.value(own.get(i).name(), given.get(i).type(), InSteps.inner("f", given.get(i).name())));
        }
        for (int i = 0; i < others.size(); i++) {
            all.add(InSteps.value(number(i), SqlType.Scalar.BIGINT, InSteps.inner("n", number(i))));
            all.add(InSteps.value(digest(i), SqlType.Scalar.VARCHAR, InSteps.inner("n", digest(i))));
        }
        all.add(InSteps.value(GIVEN, SqlType.Scalar.BIGINT, InSteps.inner("f", GIVEN)));
        SqlSource marked = new SqlSource.Subselect(InSteps.select(new SqlSource.Subselect(rows, "g", null), null, Stream.concat(
                given.stream().map(c -> InSteps.value(c.name(), c.type(), InSteps.inner("g", c.name()))), Stream.of(
                        InSteps.value(GIVEN, SqlType.Scalar.BIGINT, new SqlExpr.IntLit(1)))).toList()), "f", null);
        return InSteps.select(new SqlSource.Join(new SqlSource.Subselect(InSteps.select(new SqlSource.Dual(), null, said), "n",
                null), marked, SqlSource.Join.Kind.LEFT, new SqlExpr.BoolLit(true)), null, all);
    }

    /** The columns of {@link #staged} after the view's own. */
    static List<SqlDdl.Column> beside(List<OthersRead> others) {
        List<SqlDdl.Column> all = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            all.add(InSteps.declared(number(i), InSteps.plain(SqlDdl.ColumnType.Kind.BIGINT), false));
            all.add(InSteps.declared(digest(i), InSteps.plain(SqlDdl.ColumnType.Kind.VARCHAR), false));
        }
        all.add(InSteps.declared(GIVEN, InSteps.plain(SqlDdl.ColumnType.Kind.BIGINT), false));
        return all;
    }

    /** What puts what {@code view}'s rows, staged in {@code table}, say of {@code others} into {@link #READ}, and leaves the
     *  view's own rows there. */
    static List<SqlDml> kept(String view, String table, List<OthersRead> others) {
        List<SqlDml> all = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            all.add(new SqlDml.InsertSelect(null, TABLE, NameQuoting.BARE, READ.columns().stream().map(SqlDdl.Column::name)
                    .toList(), Set.of(), InSteps.select(InSteps.read(InSteps.temporary(table, List.of()), "s"), null, List.of(
                            InSteps.value("view_name", SqlType.Scalar.VARCHAR, InSteps.text(view)),
                            InSteps.value("access_point", SqlType.Scalar.VARCHAR, InSteps.text(others.get(i).accessPoint())),
                            InSteps.value("number", SqlType.Scalar.BIGINT, InSteps.column("s", number(i))),
                            InSteps.value("digest", SqlType.Scalar.VARCHAR, InSteps.column("s", digest(i))))).withLimit(1L)));
        }
        all.add(new SqlDml.DeleteWhere(null, table, NameQuoting.BARE, "s", Map.of(), SqlExpr.Call.of(SqlFn.IS_NULL,
                InSteps.column("s", GIVEN))));
        return all;
    }

    /** What the rows of {@code view} were read with, as {@link #READ} says it. */
    SqlExpr read(String view, String column) {
        return new SqlExpr.ScalarSubquery(InSteps.select(InSteps.read(READ, "q"), InSteps.and(EqSame.ofThePlansOwn(InSteps.column(
                "q", "view_name"), InSteps.text(view)), its("q")), List.of(InSteps.value(column, typeOf(column),
                        InSteps.column("q", column)))));
    }

    /** Why nothing lands: its product says nothing of it, so the deploy that made it is not this model's; or two views of
     *  this refresh, one of which may stand on the other, read two states of it. */
    Stream<SqlExpr.Case.When> refused(String ingest) {
        SqlExpr unsaid = InSteps.and(its("q"), SqlExpr.Call.of(SqlFn.IS_NULL, InSteps.column("q", "number")));
        SqlExpr other = InSteps.and(InSteps.and(its("q"), its("p")), InSteps.or(InSteps.not(EqSame.ofThePlansOwn(InSteps.column(
                "q", "number"), InSteps.column("p", "number"))), InSteps.not(EqSame.ofThePlansOwn(InSteps.column("q", "digest"),
                        InSteps.column("p", "digest")))));
        return Stream.of(when(InSteps.read(READ, "q"), unsaid, RaiseKind.PRODUCT_NOT_REFRESHED, accessPoint, deployment),
                when(InSteps.cross(InSteps.read(READ, "q"), InSteps.read(READ, "p")), other, RaiseKind.PRODUCT_MOVED,
                        accessPoint, ingest));
    }

    private static SqlExpr.Case.When when(SqlSource from, SqlExpr where, RaiseKind kind, String... facts) {
        return new SqlExpr.Case.When(new SqlExpr.Exists(InSteps.select(from, where, List.of(InSteps.one()))), raised(kind,
                facts));
    }

    private static SqlExpr raised(RaiseKind kind, String... facts) {
        return SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(kind, Stream.of(facts).map(InSteps::text).toList()));
    }

    private SqlExpr its(String alias) {
        return EqSame.ofThePlansOwn(InSteps.column(alias, "access_point"), InSteps.text(accessPoint));
    }

    private static SqlType typeOf(String column) {
        return RefreshedView.OF_ITSELF.stream().filter(c -> c.name().equals(column)).findFirst().orElseThrow().type();
    }

    private static String number(int i) {
        return "__number_" + (i + 1);
    }

    private static String digest(int i) {
        return "__digest_" + (i + 1);
    }
}
