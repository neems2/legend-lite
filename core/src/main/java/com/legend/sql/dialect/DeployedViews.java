// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * WHAT ONLY ITS DATABASE CAN SAY OF THE VIEWS AND FUNCTIONS lite deploys on it, a data product's access points
 * (docs/designs/2026-12-23-access-points-as-views.md): how one is made in place of the one before it, how the database
 * tells lite's own from somebody else's, and what it holds of them. Each has a comment that ends in its access point's
 * {@link #mark}: one of its name without that is somebody else's, refused and never replaced. One of lite's own only
 * grows: what would take away or change what its readers have, a column's name, place or type as the database itself says
 * it, a parameter, its kind, is refused by name, so none is ever dropped, and nothing here gives a right or takes one
 * (docs/designs/2026-12-28-who-makes-and-who-loads.md). The view's and the function's own text is a typed tree its dialect
 * renders ({@link SqlDdl.Kept}). One for each use, as its dialect is.
 */
public abstract class DeployedViews {

    /** The answer's columns. */
    public static final List<String> ANSWER = List.of("access_point", "name", "kind");

    final AnsiSqlRenderer dialect;

    DeployedViews(AnsiSqlRenderer dialect) {
        this.dialect = dialect;
    }

    /** One the model makes: its access point's path, and its text, whose names are bare ones. */
    public record Made(String path, SqlDdl.Kept text) {
        String schema() {
            return text.schema();
        }

        String name() {
            return text.name();
        }

        /** Its parameters, or null for a view. */
        @Nullable List<SqlDdl.Parameter> parameters() {
            return text instanceof SqlDdl.CreateFunction f ? f.parameters() : null;
        }

        String kind() {
            return parameters() == null ? "view" : "function";
        }
    }

    /** What is not deployed here, and why in a word or two: an access point, by its {@code path}, or what no access point is,
     *  by its {@code name}. */
    public record Unmade(@Nullable String path, @Nullable String name, String why) {
        public String kind() {
            return "left out: " + why;
        }
    }

    /** How the comment of what lite deployed for the access point {@code path} ends. */
    public static String mark(String path) {
        return "(access point " + path + ", deployed by legend-lite)";
    }

    /** The comment of what is deployed for {@code path}: its description, then its {@link #mark}. */
    public static String comment(@Nullable String description, String path) {
        return description == null || description.strip().isEmpty() ? mark(path) : description.strip() + " " + mark(path);
    }

    /** Those of {@code made} that ask who reads them. */
    public static List<Made> askingTheirReader(List<Made> made) {
        return made.stream().filter(m -> AnsiSqlRenderer.asksItsReader(m.text().body())).toList();
    }

    /** The statements that raise where the database would tell a view no user: each of {@code asking} asks who reads
     *  it, and would then answer nobody's rows. Their schemas are there by then. None where a view is always told one. */
    public List<RenderedStatement> readerTold(List<Made> asking) {
        return List.of();
    }

    /** {@code name}, a bare one, as the database's catalog holds it. */
    public abstract String held(String name);

    /** The statements that hold what is deployed to {@code made} before anything is changed, their tables and schemas there
     *  or not: one raises where a view or a function named as one of them is there and its comment does not end in that one's
     *  {@link #mark}, or it is lite's own and would lose or change what its readers have, but for a column's type. */
    public abstract List<RenderedStatement> asked(List<Made> made);

    /** The statements that raise where a column of one deployed would have another type, sent before the first of {@code
     *  made} is made, their tables there: where a statement stands by itself. */
    public List<RenderedStatement> typesAsked(List<Made> made) {
        return List.of();
    }

    /** The statements that make {@code made}, in place of lite's own of its name, which keeps what was given on it. */
    public abstract List<RenderedStatement> making(Made made);

    /** As {@link #typesAsked}, sent once each of {@code made} is made: where the database undoes them all. */
    public List<RenderedStatement> typesHeld(List<Made> made) {
        return List.of();
    }

    /** The statement that answers {@link #ANSWER}: a row for each of {@code made} and of {@code unmade}, in their
     *  order, then one for each view and function {@code schemas} hold whose comment ends in the mark of an access
     *  point that is none of {@code made}'s, which no deploy makes any more, and one for each table there, or in a schema
     *  that one of {@code tables} is in, that none of those is. {@code schemas}: every deployed product's, one that holds
     *  nothing made here too, which the database may not have. {@code tables}: every one a load or a refresh lands in, its
     *  schema said. */
    public abstract String answer(List<Made> made, List<Unmade> unmade, List<String> schemas, List<SqlDdl.CreateTable> tables);

    // ---- what the three share

    /** What is wrong with one that is there, as the number a relation has in its column {@code place}; one above zero is a
     *  column's place. */
    enum Wrong {
        TAKEN(-4), KIND(-3), FORM(-2), PARAMETERS(-1);

        final int place;

        Wrong(int place) {
            this.place = place;
        }
    }

    /** One of a name a deploy makes, as a refusal says it: its access point's path, its name, its kind and its columns. */
    record Its(String path, String name, String kind, List<String> columns) {
    }

    final List<Its> its(List<Made> made) {
        return made.stream().map(m -> new Its(m.path(), heldName(m), m.kind(), m.text().answers())).toList();
    }

    /** The text that raises the first refusal of {@code found}, a relation of {@code which}, the place of one in {@code
     *  its}, and {@code place}: one of {@code wrong}, or a column's place, the one after its last for one too many. */
    final String refused(List<Its> its, String found, Wrong... wrong) {
        return "SELECT CASE f.which" + IntStream.range(0, its.size()).mapToObj(i -> " WHEN " + i + " THEN " + refusal(its.get(i),
                "f.place", wrong)).collect(Collectors.joining()) + " ELSE NULL END FROM (" + found
                + " ORDER BY which, place LIMIT 1) AS f";
    }

    /** The refusal of {@code its} that {@code place} says, or no value where that is none. */
    final String refusal(Its its, String place, Wrong... wrong) {
        StringBuilder text = new StringBuilder("CASE ").append(place);
        for (Wrong w : wrong) {
            text.append(" WHEN ").append(w.place).append(" THEN ").append(switch (w) {
                case TAKEN -> raise(RaiseKind.DEPLOYED_NAME_TAKEN, its.path(), its.name());
                case KIND -> raise(RaiseKind.DEPLOYED_KIND_CHANGED, its.path(), its.name(), its.kind().equals("view")
                        ? "function" : "view", its.kind());
                case FORM -> raise(RaiseKind.DEPLOYED_FORM_OLD, its.path(), its.name());
                case PARAMETERS -> raise(RaiseKind.DEPLOYED_PARAMETERS_CHANGED, its.path(), its.name());
            });
        }
        for (int c = 0; c < its.columns().size(); c++) {
            text.append(" WHEN ").append(c + 1).append(" THEN ").append(raise(RaiseKind.DEPLOYED_COLUMN_CHANGED, its.path(),
                    its.name(), its.columns().get(c)));
        }
        return text.append(" WHEN ").append(its.columns().size() + 1).append(" THEN ").append(raise(
                RaiseKind.DEPLOYED_COLUMN_LOST, its.path(), its.name())).append(" ELSE NULL END").toString();
    }

    /** The refusal of {@code asking}, whose reader the database would not tell them. */
    final String untold(List<Made> asking) {
        return raise(RaiseKind.READER_UNKNOWN, asking.stream().map(Made::path).collect(Collectors.joining(", ")));
    }

    final String raise(RaiseKind kind, String... facts) {
        return dialect.newWriter().expr(SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(kind, java.util.Arrays.stream(facts)
                .<SqlExpr>map(SqlExpr.StringLit::new).toList())), 0).text();
    }

    final RenderedStatement raising(Supplier<String> text) {
        return dialect.collectingRaises(() -> new RenderedStatement(text.get(), List.of()));
    }

    static RenderedStatement sent(String text) {
        return new RenderedStatement(text, List.of());
    }

    /** A row for each of {@code made} that is {@code kept}, by its place among them all: what {@code facts} says of it. */
    static String rows(List<Made> made, Function<Made, List<String>> facts, Predicate<Made> kept) {
        return IntStream.range(0, made.size()).filter(i -> kept.test(made.get(i))).mapToObj(i -> "(" + i + ", " + String.join(
                ", ", facts.apply(made.get(i))) + ")").collect(Collectors.joining(", "));
    }

    static String rows(List<Made> made, Function<Made, List<String>> facts) {
        return rows(made, facts, m -> true);
    }

    final String heldName(Made m) {
        return held(m.schema()) + "." + held(m.name());
    }

    /** The schema {@code table} is in, as the database's catalog holds it. */
    final String heldSchema(SqlDdl.CreateTable table) {
        String schema = java.util.Objects.requireNonNull(table.schema());
        return table.quoting().schema() ? schema : held(schema);
    }

    final String heldName(SqlDdl.CreateTable table) {
        return heldSchema(table) + "." + (table.quoting().table() ? table.table() : held(table.table()));
    }

    /** {@code names} as a list of literals, for an {@code IN}: of one that nothing is named, where there are none. */
    final String listed(java.util.stream.Stream<String> names) {
        String all = names.distinct().map(this::literal).collect(Collectors.joining(", "));
        return all.isEmpty() ? literal("") : all;
    }

    final String literal(String text) {
        return dialect.stringLit(text);
    }

    final String named(Made m) {
        return dialect.keptName(m.schema(), m.name());
    }

    /** {@code made}'s schemas, each once, in order. */
    public static List<String> schemas(List<Made> made) {
        return new ArrayList<>(made.stream().map(Made::schema).collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    /** The rows the model itself gives, each a SELECT of an order and {@link #ANSWER}'s three, their columns named by
     *  {@code column}. */
    final List<String> known(List<Made> made, List<Unmade> unmade, java.util.function.UnaryOperator<String> column) {
        List<String> rows = new ArrayList<>();
        for (Made m : made) {
            rows.add(row(rows.size(), literal(m.path()), literal(heldName(m)), literal(m.kind()), column));
        }
        for (Unmade u : unmade) {
            rows.add(row(rows.size(), orNull(u.path()), orNull(u.name()), literal(u.kind()), column));
        }
        return rows;
    }

    private String orNull(@Nullable String text) {
        return text == null ? "NULL" : literal(text);
    }

    /** What the answer calls a table that none of the deployment's ingests has. */
    static final String STRAY = "table of no ingest it deploys";

    /** What a row of the answer selects; {@code column}: how its columns are named. */
    static String row(int order, String path, String name, String kind,
            java.util.function.UnaryOperator<String> column) {
        return "SELECT " + order + " AS " + column.apply("ord") + ", " + path + " AS " + column.apply(ANSWER.get(0)) + ", "
                + name + " AS " + column.apply(ANSWER.get(1)) + ", " + kind + " AS " + column.apply(ANSWER.get(2));
    }

    /** {@code made}'s paths, as a list of literals. */
    final String paths(List<Made> made) {
        return listed(made.stream().map(Made::path));
    }
}
