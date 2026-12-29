// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.DialectCapability;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * {@link DeployedViews} on Postgres. Making either is undone with its transaction, and each is put in place of the one
 * before it with its rights kept ({@code CREATE OR REPLACE}), which Postgres itself refuses of a view whose columns do more
 * than grow. A function's columns are those of an empty view beside it, since Postgres takes a new last one of a view and
 * none of a function's own. A new function is one that everybody may call unless its owner's defaults say otherwise: where
 * they do not, none is made.
 */
final class PostgresDeployedViews extends DeployedViews {

    /** The views and the functions of the database: each one's schema, name, comment and kind, the relation whose columns it
     *  answers, and a function's own number and its parameters' names. */
    private static final String HELD = "(SELECT n.nspname AS s, c.relname AS n, obj_description(c.oid, 'pg_class') AS c,"
            + " 'view' AS k, c.oid AS answers, NULL::oid AS f, NULL::text[] AS takes FROM pg_class c JOIN pg_namespace n ON n.oid"
            + " = c.relnamespace WHERE c.relkind = 'v' UNION ALL SELECT n.nspname, p.proname, obj_description(p.oid, 'pg_proc'),"
            + " 'function', t.typrelid, p.oid, p.proargnames FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace JOIN"
            + " pg_type t ON t.oid = p.prorettype)";

    private static final String MARKED = "'\\(access point ([^ ]+), deployed by legend-lite\\)$'";

    /** What begins and ends a text Postgres runs as one block. */
    private static final String BLOCK = "$lite$";

    PostgresDeployedViews(Postgres dialect) {
        super(dialect);
    }

    @Override
    public boolean ownersRights() {
        return true;
    }

    /** {@inheritDoc} A view that is not there, in a schema or without; a function, and its schema; then a right. */
    @Override
    List<Refusal> refusals(com.legend.sql.SqlSource.Deployed read) {
        return List.of(new Refusal(RaiseKind.PRODUCT_NOT_DEPLOYED, read.arguments().isEmpty() ? List.of("42P01")
                : List.of("42883", "3F000")), new Refusal(RaiseKind.PRODUCT_NOT_ALLOWED, List.of("42501")));
    }

    @Override
    public String held(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    @Override
    public List<RenderedStatement> asked(List<Made> made) {
        List<Made> functions = made.stream().filter(m -> m.parameters() != null).toList();
        List<Its> its = new ArrayList<>(its(made));
        List<String> rows = new ArrayList<>();
        for (Made m : made) {
            List<SqlDdl.Parameter> parameters = m.parameters();
            rows.add(row(rows.size(), m, m.name(), m.kind(), parameters == null ? "NULL" : "to_regprocedure(" + literal(called(m))
                    + ")", parameters == null ? "NULL" : names(parameters.stream().map(SqlDdl.Parameter::name))));
        }
        for (Made m : functions) {
            String beside = besideDropped(m);
            its.add(new Its(m.path(), held(m.schema()) + "." + held(Postgres.beside(m.name())), "view", m.text().answers(), beside,
                    beside, beside));
            rows.add(row(rows.size(), m, Postgres.beside(m.name()), "view", "NULL", "NULL"));
        }
        List<RenderedStatement> asked = new ArrayList<>();
        asked.add(raising(() -> refused(its, "SELECT * FROM (SELECT m.which, CASE WHEN right(coalesce(o.c, ''), length(m.mark)) <>"
                + " m.mark THEN " + Wrong.TAKEN.place + " WHEN o.k <> m.kind THEN " + Wrong.KIND.place + " WHEN o.k = 'function' AND"
                + " o.answers IS DISTINCT FROM to_regclass(m.beside)::oid THEN " + Wrong.FORM.place + " WHEN o.f IS DISTINCT FROM"
                + " m.called::oid OR o.takes IS DISTINCT FROM m.takes THEN " + Wrong.PARAMETERS.place + " ELSE (SELECT min(a.attnum)"
                + " FROM pg_attribute a WHERE a.attrelid = o.answers AND a.attnum > 0 AND (a.attname IS DISTINCT FROM"
                + " m.columns[a.attnum] OR a.atttypid <> m.types[a.attnum])) END AS place FROM " + HELD + " AS o JOIN (VALUES "
                + String.join(", ", rows) + ") AS m(which, s, n, kind, mark, beside, called, takes, columns, types) ON o.s = m.s AND"
                + " o.n = m.n) AS w WHERE place IS NOT NULL", Wrong.values())));
        if (!functions.isEmpty()) {
            asked.add(raising(() -> "SELECT CASE WHEN EXISTS (SELECT FROM (SELECT coalesce((SELECT d.defaclacl FROM pg_default_acl"
                    + " d WHERE d.defaclrole = r.oid AND d.defaclnamespace = 0 AND d.defaclobjtype = 'f'), acldefault('f', r.oid))"
                    + " AS given FROM pg_roles r WHERE r.rolname = current_user UNION ALL SELECT d.defaclacl FROM pg_default_acl d"
                    + " JOIN pg_roles r ON r.oid = d.defaclrole JOIN pg_namespace n ON n.oid = d.defaclnamespace WHERE r.rolname ="
                    + " current_user AND d.defaclobjtype = 'f' AND n.nspname IN (" + listed(functions.stream().map(m ->
                            held(m.schema()))) + ")) AS d CROSS JOIN LATERAL aclexplode(d.given) AS a WHERE a.grantee = 0) THEN "
                    + raise(RaiseKind.FUNCTIONS_ARE_EVERYBODYS, functions.stream().map(Made::path).collect(Collectors.joining(
                            ", "))) + " ELSE NULL END"));
        }
        return asked;
    }

    /** The row of what {@code m} makes by {@code name}: a function's own columns have the types that lite gives them, and a
     *  view's those of what it reads. */
    private String row(int which, Made m, String name, String kind, String called, String takes) {
        return "(" + which + ", " + literal(held(m.schema())) + ", " + literal(held(name)) + ", " + literal(kind) + ", "
                + literal(mark(m.path())) + ", " + (kind.equals("view") ? "NULL" : literal(dialect.keptName(m.schema(),
                        Postgres.beside(m.name())))) + ", " + called + "::regprocedure, " + takes + "::name[]::text[], " + names(m
                                .text().answers().stream()) + "::name[], " + (m.text() instanceof SqlDdl.CreateFunction f
                                        ? "ARRAY[" + f.returns().stream().map(c -> literal(dialect.argumentType(c.type())))
                                                .collect(Collectors.joining(", ")) + "]" : "NULL") + "::regtype[]::oid[])";
    }

    private String names(Stream<String> names) {
        return "ARRAY[" + names.map(n -> literal(held(n))).collect(Collectors.joining(", ")) + "]";
    }

    /** {@inheritDoc} A function's name alone is enough here where one has it; the view beside it goes last, since the
     *  function returns its rows. */
    @Override
    String dropped(Made made, @Nullable String called) {
        return "DROP FUNCTION " + (called == null ? named(made) : called) + "; " + besideDropped(made);
    }

    private String besideDropped(Made made) {
        return "DROP VIEW " + dialect.keptName(made.schema(), Postgres.beside(made.name()));
    }

    @Override
    public List<RenderedStatement> making(Made made) {
        return switch (made.text()) {
            case SqlDdl.CreateView view -> List.of(making(view, made), sent("COMMENT ON VIEW " + named(made) + " IS "
                    + literal(view.comment())));
            case SqlDdl.CreateFunction function -> making(function, made);
        };
    }

    /** {@inheritDoc} Which column Postgres did not take it for, it says by its first name alone: the view is made once more
     *  by a name of its own, and the two compared; the refusal undoes both. */
    private RenderedStatement making(SqlDdl.CreateView view, Made made) {
        String make = dialect.render(view);
        String other = dialect.keptName(view.schema(), "legend_lite as it would be");
        String again = dialect.render(new SqlDdl.CreateView(view.schema(), "legend_lite as it would be", view.columns(),
                view.comment(), view.body(), view.raises()));
        return raising(() -> "DO " + BLOCK + " BEGIN " + block(make) + "; EXCEPTION WHEN invalid_table_definition THEN "
                + again + "; PERFORM " + refusal(its(List.of(made)).getFirst(), "(SELECT min(a.attnum) FROM pg_attribute a JOIN"
                        + " pg_attribute w ON w.attrelid = " + literal(other) + "::regclass AND w.attnum = a.attnum WHERE a.attrelid = "
                        + literal(named(made)) + "::regclass AND a.attnum > 0 AND (a.atttypid, a.atttypmod, a.attcollation) IS"
                        + " DISTINCT FROM (w.atttypid, w.atttypmod, w.attcollation))") + "; RAISE; END " + BLOCK);
    }

    private List<RenderedStatement> making(SqlDdl.CreateFunction function, Made made) {
        String beside = Postgres.beside(function.name());
        if (beside.getBytes(StandardCharsets.UTF_8).length > LONGEST) {
            throw new DialectCapability("its columns are those of a view beside it, whose name '" + beside + "' would be longer"
                    + " than " + LONGEST + " bytes");
        }
        String its = dialect.keptName(function.schema(), beside);
        return Stream.of("CREATE OR REPLACE VIEW " + its + " " + dialect.keptNames(function.answers()) + " AS SELECT "
                + function.returns().stream().map(c -> "CAST(NULL AS " + dialect.argumentType(c.type()) + ")").collect(
                        Collectors.joining(", ")) + " WHERE false", "COMMENT ON VIEW " + its + " IS " + literal("The columns of "
                                + heldName(made) + " " + mark(made.path())), dialect.render(function),
                "COMMENT ON FUNCTION " + called(made) + " IS " + literal(function.comment())).map(DeployedViews::sent).toList();
    }

    /** The bytes of the longest name. */
    private static final int LONGEST = 63;

    private static String block(String statement) {
        if (statement.contains(BLOCK)) {
            throw new DialectCapability("a view's text holds " + BLOCK + ", which ends the"
                    + " block Postgres makes it in");
        }
        return statement;
    }

    @Override
    public String answer(List<Made> made, List<Unmade> unmade, List<Behind> behind, List<String> schemas,
            List<SqlDdl.CreateTable> tables) {
        List<String> rows = known(made, unmade, behind, c -> c);
        String path = "substring(o.c from " + MARKED + ")";
        // the view beside a function goes with it
        rows.add(row(rows.size(), path, "o.s || '.' || o.n", "'left over ' || o.k", c -> c) + " FROM " + HELD
                + " AS o WHERE o.s IN (" + listed(schemas.stream().map(this::held)) + ") AND o.c ~ " + MARKED + " AND " + path
                + " NOT IN (" + paths(made) + ") AND NOT EXISTS (SELECT FROM pg_proc p JOIN pg_type t ON t.oid = p.prorettype"
                + " WHERE o.k = 'view' AND t.typrelid = o.answers)");
        rows.add(row(rows.size(), "NULL", "n.nspname || '.' || c.relname", literal(STRAY), c -> c) + " FROM pg_class c JOIN"
                + " pg_namespace n ON n.oid = c.relnamespace WHERE c.relkind IN ('r', 'p') AND n.nspname IN (" + listed(
                        Stream.concat(schemas.stream().map(this::held), tables.stream().map(this::heldSchema)))
                + ") AND n.nspname || '.' || c.relname NOT IN (" + listed(tables.stream().map(this::heldName)) + ")");
        return "SELECT a." + ANSWER.get(0) + ", a." + ANSWER.get(1) + ", a." + ANSWER.get(2) + " FROM ("
                + String.join(" UNION ALL ", rows) + ") AS a ORDER BY a.ord, a." + ANSWER.get(1);
    }
}
