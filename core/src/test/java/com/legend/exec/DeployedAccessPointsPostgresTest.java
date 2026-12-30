// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.error.DataError;
import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;
import com.legend.testing.EmbeddedPostgres;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link DeployedAccessPoints} on a Postgres server. A reader signs in as the server's own account, or as a role the
 *  test makes. */
class DeployedAccessPointsPostgresTest extends DeployedAccessPointsPast {

    private final List<Sessions.Session> databases = new ArrayList<>();
    private final Map<String, String> names = new HashMap<>();
    private final List<String> roles = new ArrayList<>();

    @Override
    DatabaseType type() {
        return DatabaseType.Postgres;
    }

    @Override
    String noRoomForThePastOf(String id) {
        return "its name, " + id + "_as_of, would be longer than Postgres keeps (63 bytes)";
    }

    /** The connection names no user, so its driver signs in as the account this test runs as: the server's own, which
     *  the target's {@code user.name} says. */
    @Override
    Db database() {
        databases.add(TestBackends.postgresToDeployOn());
        String name = server().texts("SELECT current_database()").getFirst().getFirst();
        String body = "type: Postgres; specification: Static { name: '" + name + "'; host: '127.0.0.1'; port: "
                + EmbeddedPostgres.shared().port() + "; }; auth: Test;";
        names.put(body, name);
        return new Db(body, "t", null);
    }

    @Override
    boolean keepsPairsOfTwoKindsOfNumber() {
        return false;
    }

    private Fixture server() {
        return Fixture.on(databases.getLast());
    }

    @AfterEach
    void drop() {
        databases.forEach(Sessions.Session::close);
        try (Sessions.Session any = TestBackends.of(DatabaseType.Postgres).openWorkspaceSession()) {
            roles.forEach(role -> Fixture.on(any).execute("DROP ROLE IF EXISTS " + role));
        }
    }

    @Override
    List<String> read(Project p, String zone, String sql) {
        return read(p, "postgres", zone, sql);
    }

    private List<String> read(Project p, String user, String zone, String sql) {
        return read(p, user, zone, List.of(), sql);
    }

    /** {@code sql}'s rows, read by {@code user} in a session that has first run {@code first}. */
    private List<String> read(Project p, String user, String zone, List<String> first, String sql) {
        try (Sessions.Session reader = TestBackends.postgresAt("jdbc:postgresql://127.0.0.1:" + EmbeddedPostgres.shared().port()
                + "/" + names.get(p.database.body()) + "?user=" + user)) {
            Fixture asked = Fixture.on(reader, DatabaseType.Postgres);
            asked.execute("SET TimeZone = '" + zone + "'");
            first.forEach(asked::execute);
            return asked.texts(sql).stream().map(r -> String.join(",", r)).toList();
        }
    }

    /** {@inheritDoc} The driver takes no session that writes a date another way, so the stranger is a function that
     *  sets each for its own call. */
    @Override
    List<String> readAsAStranger(Project p, String zone, List<String> columns, String from) {
        String stranger = "t_stranger_" + Long.toHexString(System.nanoTime());
        StringBuilder sets = new StringBuilder();
        strangers(zone).forEach((name, value) -> sets.append(" SET ").append(name).append(" = ").append(value));
        // a function takes a hundred arguments at most: the columns are joined fifty at a time
        List<String> joined = new ArrayList<>();
        for (int i = 0; i < columns.size(); i += 50) {
            joined.add("concat_ws(',', " + String.join(", ", columns.subList(i, Math.min(i + 50, columns.size()))) + ")");
        }
        p.change("CREATE FUNCTION " + stranger + "() RETURNS SETOF text LANGUAGE sql" + sets + " AS $f$ SELECT concat_ws(',', "
                + String.join(", ", joined) + ") FROM " + from + " ORDER BY 1 $f$");
        return read(p, zone, "SELECT * FROM " + stranger + "()");
    }

    @Override
    Map<String, String> strangers(String zone) {
        Map<String, String> set = new java.util.LinkedHashMap<>();
        set.put("TimeZone", "'" + zone + "'");
        set.put("DateStyle", "'German, DMY'");
        set.put("IntervalStyle", "'sql_standard'");
        set.put("timezone_abbreviations", "'India'");
        set.put("extra_float_digits", "-3");
        set.put("bytea_output", "'escape'");
        // read when a text is made, which a view's and a function's body was by lite: a reader's change nothing
        set.put("array_nulls", "off");
        set.put("transform_null_equals", "on");
        set.put("standard_conforming_strings", "off");
        set.put("escape_string_warning", "off");
        set.put("backslash_quote", "off");
        set.put("quote_all_identifiers", "on");
        set.put("search_path", "pg_temp");
        return set;
    }

    @Override
    String named(String name, String value) {
        return name + " => " + value;
    }

    @Override
    String list(String... values) {
        return "ARRAY[" + String.join(", ", values) + "]";
    }

    @Override
    String emptyList() {
        return "'{}'";
    }

    @Override
    String unmarked(String name) {
        return "COMMENT ON FUNCTION " + name + "(VARCHAR, DATE) IS NULL";
    }

    /** A reader with a right on the view alone reads it, and one with none does not; a function is called by those
     *  given the right to, and by nobody else. Rights stay when it is deployed again, with one more column too. */
    @Test
    void aReaderNeedsARightOnTheViewAndNoneOnItsTables() throws Exception {
        Db database = database();
        Project p = new Project(database, FIRST);
        p.load(TRADES);
        p.deploy();
        String reader = "ap_reader_" + Long.toHexString(System.nanoTime());
        String other = "ap_other_" + Long.toHexString(System.nanoTime());
        roles.addAll(List.of(reader, other));
        String at = p.deployed("at") + "(VARCHAR, DATE)";
        p.change("CREATE ROLE " + reader + " LOGIN", "CREATE ROLE " + other + " LOGIN", "GRANT USAGE ON SCHEMA t__desk TO "
                + reader + ", " + other, "GRANT SELECT ON " + p.deployed("trades") + " TO " + reader, "GRANT EXECUTE ON FUNCTION "
                        + at + " TO " + reader);
        String its = "SELECT CAST(ID AS VARCHAR) FROM " + p.deployed("trades") + " ORDER BY 1";
        String called = "SELECT CAST(ID AS VARCHAR) FROM " + called(p.deployed("at"), "'XLON'", "DATE '2026-01-01'");
        for (int deploys = 1; deploys <= 2; deploys++) {
            assertEquals(List.of("1", "2", "3"), read(p, reader, UTC, its));
            assertEquals(List.of("1"), read(p, reader, UTC, called));
            refused("permission denied for table trade", () -> read(p, reader, UTC, "SELECT id FROM public.trade"));
            refused("permission denied for view trades", () -> read(p, other, UTC, its));
            refused("permission denied for function at", () -> read(p, other, UTC, called));
            p.deploy();
        }
        new Project(database, SECOND).deploy();
        assertEquals(List.of("5"), read(p, reader, UTC, "SELECT CAST(TWICE AS VARCHAR) FROM " + p.deployed("trades")
                + " WHERE ID = 1"));
        assertEquals(List.of("2.5"), read(p, reader, UTC, called.replace("CAST(ID", "CAST(QTY")));
        refused("permission denied for view trades", () -> read(p, other, UTC, its));
        refused("permission denied for function at", () -> read(p, other, UTC, called));
        // taken away as a refusal says, it is its readers' no more until they are given it again
        Project less = new Project(database, "trades: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID]))");
        String said = String.valueOf(assertThrows(com.legend.error.DataError.class, less::deploy).getMessage());
        assertEquals("DROP VIEW t__desk.trades; DROP FUNCTION IF EXISTS t__desk.trades_as_of; DROP TYPE IF EXISTS"
                + " t__desk.trades_as_of", droppedBy(said));
        p.change(droppedBy(said));
        less.deploy();
        refused("permission denied for view trades", () -> read(p, reader, UTC, its));
        p.change("GRANT SELECT ON " + p.deployed("trades") + " TO " + reader);
        assertEquals(List.of("1", "2", "3"), read(p, reader, UTC, its));
    }

    /** Where everybody may call each function an account makes, a deploy that has one makes nothing and says what an
     *  administrator does; one of views alone is as ever, but for its past, which nobody is given, and the answer says why. Once
     *  the administrator has done it, the next deploy makes that too, and one there already grows whatever is said later. */
    @Test
    void whereEverybodyMayCallAFunctionNoneIsMade() throws Exception {
        Db database = database();
        Project p = new Project(database, FIRST);
        String revoke = "ALTER DEFAULT PRIVILEGES REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC";
        List<List<String>> opened = List.of(List.of("ALTER DEFAULT PRIVILEGES GRANT EXECUTE ON FUNCTIONS TO PUBLIC"),
                List.of(revoke, "CREATE SCHEMA t__desk", "ALTER DEFAULT PRIVILEGES IN SCHEMA t__desk GRANT EXECUTE ON FUNCTIONS TO"
                        + " PUBLIC"));
        for (List<String> open : opened) {
            p.change(open.toArray(String[]::new));
            refused("everybody may call each new function of the account that deploys here, so none is made (t::Desk.at,"
                    + " t::Desk.every): an administrator runs ALTER DEFAULT PRIVILEGES FOR ROLE <that account> REVOKE EXECUTE ON"
                    + " FUNCTIONS FROM PUBLIC in this database, once", p::deploy);
            refused("does not exist", () -> read(p, UTC, "SELECT ID FROM " + p.deployed("trades")));
        }
        Project views = new Project(database, "one: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID]))");
        views.load(TRADES);
        assertEquals(List.of(("t::Desk.one,t__desk.one,view,\"none: everybody may call each new function of the account that deploys"
                + " here, so t__desk.one_as_of is not made: an administrator runs ALTER DEFAULT PRIVILEGES FOR ROLE <that account>"
                + " REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC in this database, once, before the next deploy\"").toLowerCase(Locale.ROOT),
                record("refreshed").formatted("t"), record("refreshed_from").formatted("t")),
                views.deploy());
        assertEquals(List.of("1", "2", "3"), views.read(UTC, "ID", p.deployed("one")));
        assertEquals(List.of("0"), read(p, UTC, "SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace WHERE"
                + " n.nspname = 't__desk'"));
        String asked = "|#P{t::Desk.one_as_of(%latest)}#";
        refused("t::Desk.one_as_of (t__desk.one_as_of(TIMESTAMP)) is not there as this model has it: deploy t::On first,"
                + " and read what its answer says of it. The database says: ERROR: function t__desk.one_as_of(timestamp"
                + " without time zone) does not exist", () -> views.query(asked));
        p.change("ALTER DEFAULT PRIVILEGES IN SCHEMA t__desk REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC");
        assertEquals(views.lines(dated("one", "view"), record("refreshed"), record("refreshed_from")), views.deploy());
        assertEquals(3, views.query(asked).size());
        p.change(opened.getFirst().getFirst());
        Project more = new Project(database, "one: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID, VENUE]))");
        assertEquals(views.lines(dated("one", "view"), record("refreshed"), record("refreshed_from")), more.deploy());
        assertEquals(List.of("1,XLON", "2,XNYS", "3,"), inOrder(more.query("|#P{t::Desk.one_as_of(%latest)}#")));
        assertEquals(List.of("0"), read(p, UTC, "SELECT count(*) FROM pg_proc p CROSS JOIN aclexplode(coalesce(p.proacl, acldefault("
                + "'f', p.proowner))) a WHERE p.proname = 'one_as_of' AND a.grantee = 0"));
        p.change("DROP SCHEMA t__desk CASCADE", revoke);
        assertEquals(p.lines(FIRST_SAID), p.deploy());
    }

    /** Functions in the form an earlier lite made are refused by the first one's name, with the one statement that takes away
     *  all of them, and once it is run a deploy makes each. Where somebody else has a function of one's name, that is what is
     *  said, and no statement that would take theirs away. */
    @Test
    void aFunctionOfAnEarlierFormIsRefusedByName() throws Exception {
        Project p = new Project(database(), "one: LH(n: Integer[1]|#I{%1$s::Trades.TRADE}#->latest()->filter(t|$t.ID <= $n)"
                + "->select(~[ID])), two: LH(n: Integer[1]|#I{%1$s::Trades.TRADE}#->latest()->filter(t|$t.ID <= $n)"
                + "->select(~[ID, VENUE]))");
        p.load(TRADES);
        p.change("CREATE SCHEMA t__desk");
        String every = "DROP FUNCTION IF EXISTS t__desk.one, t__desk.one_as_of, t__desk.two, t__desk.two_as_of";
        // one of them and then both, the second of other parameters than the model's
        for (String its : List.of("two(n BIGINT, m BIGINT) RETURNS TABLE(id BIGINT, venue VARCHAR)", "one(n BIGINT) RETURNS TABLE(id BIGINT)")) {
            String name = its.substring(0, 3);
            p.change("CREATE FUNCTION t__desk." + its + " LANGUAGE sql BEGIN ATOMIC SELECT 7" + (name.equals("two") ? ", 'x'" : "")
                    + "; END");
            refused("the access point t::Desk." + name + " is deployed as t__desk." + name + ", and something of that name is there"
                    + " that legend-lite did not deploy for it: it is left as it was", p::deploy);
            p.change("COMMENT ON FUNCTION t__desk." + name + " IS '(access point t::Desk." + name + ", deployed by legend-lite)'");
            refused("the access point t::Desk." + name + " is deployed as t__desk." + name + " by an earlier legend-lite, in a form"
                    + " that the database turns into no other: have " + every + " run, which is every function of this deployment, and"
                    + " deploy again: whoever reads one loses it, until they are given the right again", p::deploy);
            assertEquals(List.of("7"), read(p, UTC, "SELECT ID FROM " + p.deployed(name) + (name.equals("two") ? "(1, 2)" : "(1)")));
        }
        p.change("COMMENT ON FUNCTION t__desk.two IS NULL");
        refused("the access point t::Desk.two is deployed as t__desk.two, and something of that name is there that legend-lite did"
                + " not deploy for it: it is left as it was", p::deploy);
        p.change(every);
        p.deploy();
        assertEquals(List.of("1", "2"), p.read(UTC, "ID", p.deployed("two") + "(2)"));
        // what gives the past of one is held to the same, and goes by the same statement
        p.change("DROP FUNCTION t__desk.two_as_of", "CREATE FUNCTION t__desk.two_as_of(n BIGINT, known_at TIMESTAMP) RETURNS"
                + " TABLE(id BIGINT, venue VARCHAR) LANGUAGE sql BEGIN ATOMIC SELECT 7, 'x'; END", "COMMENT ON FUNCTION"
                        + " t__desk.two_as_of IS '(access point t::Desk.two_as_of, deployed by legend-lite)'");
        refused("the access point t::Desk.two is deployed as t__desk.two_as_of by an earlier legend-lite, in a form that the database"
                + " turns into no other: have " + every + " run", p::deploy);
        p.change(every);
        p.deploy();
        assertEquals(List.of("1", "2"), p.read(UTC, "ID", p.deployed("two_as_of") + "(2, " + NOW + ")"));
    }

    /** One who reads two of them the other way round than a deploy replaces them waits for it while it waits for them: Postgres
     *  takes one of the two back, and a deploy goes through all the same. */
    @Test
    void aDeployThatIsTakenBackForADeadlockRunsAgain() throws Exception {
        Project p = new Project(database(), "one: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID])), two: LH(|#I{%1$s::Trades.TRADE}#"
                + "->latest()->select(~[ID]))");
        p.load(TRADES);
        p.deploy();
        // fewer times than a deploy runs again
        java.util.concurrent.CompletableFuture<Void> reader = java.util.concurrent.CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 5; i++) {
                try {
                    p.change("BEGIN; SELECT * FROM t__desk.two; SELECT pg_sleep(0.3); SELECT * FROM t__desk.one; COMMIT");
                } catch (RuntimeException refused) {
                    assertTrue(String.valueOf(refused.getMessage()).contains("deadlock detected"), refused.getMessage());
                }
            }
        });
        while (!reader.isDone()) {
            p.deploy();
        }
        reader.join();
        assertEquals(List.of("1", "2", "3"), p.read(UTC, "ID", p.deployed("two")));
    }

    /** One that an earlier lite made, where the model has a view of its name now, is taken away by what the refusal says, run as
     *  the one text it is: that function returns no type of its name. */
    @Test
    void aFunctionOfAnEarlierFormThatIsAViewNowIsTakenAwayAsTheRefusalSays() throws Exception {
        Project p = new Project(database(), "one: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID]))");
        p.load(TRADES);
        p.change("CREATE SCHEMA t__desk", "CREATE FUNCTION t__desk.one(n BIGINT) RETURNS TABLE(id BIGINT) LANGUAGE sql BEGIN ATOMIC"
                + " SELECT 7; END", "COMMENT ON FUNCTION t__desk.one IS '(access point t::Desk.one, deployed by legend-lite)'");
        String said = String.valueOf(assertThrows(com.legend.error.DataError.class, p::deploy).getMessage());
        assertEquals("DROP FUNCTION t__desk.one; DROP TYPE IF EXISTS t__desk.one; DROP FUNCTION IF EXISTS t__desk.one_as_of; DROP"
                + " TYPE IF EXISTS t__desk.one_as_of", droppedBy(said));
        p.change(droppedBy(said));
        assertEquals(p.lines(dated("one", "view"), record("refreshed"), record("refreshed_from")), p.deploy());
        assertEquals(List.of("1", "2", "3"), p.read(UTC, "ID", p.deployed("one")));
    }

    /** The type that a function's rows are of, which has its name: somebody else's of it, or a table, is refused; lite's own is
     *  listed once its function is dropped by hand and the model has none, and not before, since it goes with it; and no list of
     *  the database's tables and views shows it. */
    @Test
    void theTypeOfAFunctionsRowsIsLitesOwn() throws Exception {
        String one = "one: LH(|#I{%1$s::Trades.TRADE}#->latest()->select(~[ID]))";
        Db database = database();
        Project p = new Project(database, one + ", " + "at: LH(n: Integer[1]|#I{%1$s::Trades.TRADE}#->latest()"
                + "->filter(t|$t.ID <= $n)->select(~[ID]))");
        p.change("CREATE SCHEMA t__desk");
        for (String theirs : List.of("TYPE t__desk.at AS (x INTEGER)", "TYPE t__desk.at AS ENUM ('x')", "TABLE t__desk.at (x INTEGER)")) {
            p.change("CREATE " + theirs);
            refused("the access point t::Desk.at is deployed as t__desk.at, and something of that name is there that legend-lite"
                    + " did not deploy for it: it is left as it was", p::deploy);
            p.change("DROP " + theirs.substring(0, theirs.indexOf(' ')) + " t__desk.at");
        }
        p.deploy();
        assertEquals(List.of("one"), read(p, UTC, "SELECT table_name FROM information_schema.tables WHERE table_schema = 't__desk'"
                + " AND table_name NOT LIKE '%refreshed%'"));
        Project fewer = new Project(database, one);
        String past = "t::desk.at_as_of,t__desk.at_as_of,left over function,";
        String state = "t::desk.at_refreshed,t__desk.at_refreshed,left over view,";
        assertEquals(p.lines(dated("one", "view"), record("refreshed"), record("refreshed_from"),
                "t::desk.at,t__desk.at,left over function,", past, state), fewer.deploy());
        p.change("DROP FUNCTION t__desk.at");
        assertEquals(p.lines(dated("one", "view"), record("refreshed"), record("refreshed_from"),
                "t::desk.at,t__desk.at,left over type,", past, state), fewer.deploy());
        p.change("DROP TYPE t__desk.at", "DROP FUNCTION t__desk.at_as_of", "DROP TYPE t__desk.at_as_of");
        assertEquals(p.lines(dated("one", "view"), record("refreshed"), record("refreshed_from"), state), fewer.deploy());
    }

    /** A person given the product and nothing else reads each kind of its access points through lite, whatever a query does
     *  with it, and gets what its owner gets; what the product reads stays closed to them. */
    @Test
    void aReaderGivenTheProductAloneReadsItThroughLite() throws Exception {
        Db database = database();
        Project p = new Project(database, FIRST);
        p.load(TRADES);
        p.deploy();
        String reader = "ap_reader_" + Long.toHexString(System.nanoTime());
        roles.add(reader);
        p.change("CREATE ROLE " + reader + " LOGIN", "GRANT USAGE ON SCHEMA t__desk TO " + reader, "GRANT SELECT ON "
                + p.deployed("trades") + " TO " + reader, "GRANT EXECUTE ON FUNCTION " + p.deployed("at")
                        + "(VARCHAR, DATE) TO " + reader, "GRANT EXECUTE ON FUNCTION " + p.deployed("every")
                                + "(BIGINT, DOUBLE PRECISION, BOOLEAN, TIMESTAMP) TO " + reader);
        Map<String, List<String>> asked = ofTheProduct(database.own());
        Project theirs = signedIn(database);
        for (Map.Entry<String, List<String>> one : asked.entrySet()) {
            assertEquals(one.getValue(), p.query(one.getKey()), one.getKey());
            assertEquals(one.getValue(), through(theirs, reader, one.getKey(), Map.of()), one.getKey());
        }
        assertEquals(List.of("3"), p.query("|#I{t::Trades.TRADE}#->latest()->filter(t|($t.VENUE == []) && ($t.DAY >="
                + " %2026-01-01))->select(~[ID])"));
        com.legend.planner.RuleCheck rule = com.legend.planner.RuleCheck.of(theirs.ctx, "t::Rules", 5, "t::On");
        assertEquals(List.of("1,2.5,more than three,53f2e7fe959050845a2dc4c7e049f86b,1"), through(theirs, reader, rule.query(), Map.of()), "a rule on the product");
        String given = "{venue: String[1]|#P{t::Desk.at($venue, %2026-01-01)}#->select(~[ID, VENUE])}";
        assertEquals(List.of("2,XNYS"), through(theirs, reader, given, Map.of("venue", "XNYS")));
        refused("permission denied for table trade", () -> through(theirs, reader, "|#I{t::Trades.TRADE}#->latest()",
                Map.of()));
    }

    /** A product that is not deployed, or that its reader may not read, is refused by its access point's name and the one an
     *  administrator gives rights on, with what to do and the database's own words: of who has every table too. */
    @Test
    void whatIsNotDeployedOrNotTheirsIsRefusedByTheProductsName() throws Exception {
        Db database = database();
        Project p = new Project(database, FIRST);
        p.load(TRADES);
        String view = "t::Desk.trades (t__desk.trades)";
        String function = "t::Desk.at (t__desk.at(VARCHAR, DATE))";
        String trades = "|#P{t::Desk.trades}#->size()";
        String at = "|#P{t::Desk.at('XLON', %2026-01-01)}#->size()";
        String notThere = " is not there as this model has it: deploy " + p.deployment() + " first, and read what its answer says of it."
                + " The database says: ERROR: ";
        refused(view + notThere + "relation \"t__desk.trades\" does not exist", () -> p.query(trades));
        refused(function + notThere + "schema \"t__desk\" does not exist", () -> p.query(at));
        refused("the database refused a statement that reads " + view + " and something else: one of them is not there as this model has it (deploy "
                + p.deployment() + " first, and read what its answer says of it), or this account may not use it (ask for access to"
                + " it). The database says: ERROR: ",
                () -> p.query("|#P{t::Desk.trades}#->select(~[ID])->concatenate(#I{t::Trades.TRADE}#->latest()->select(~[ID]))"));
        p.deploy();
        assertEquals(List.of("3"), p.query(trades));
        String reader = "ap_reader_" + Long.toHexString(System.nanoTime());
        roles.add(reader);
        p.change("CREATE ROLE " + reader + " LOGIN", "REVOKE EXECUTE ON FUNCTION " + p.deployed("at")
                + "(VARCHAR, DATE) FROM PUBLIC");
        Project theirs = signedIn(database);
        for (String named : List.of(view, function)) {
            refused("this account may not read " + named + ": ask for access to it. The database says: ERROR: permission denied"
                    + " for schema t__desk", () -> through(theirs, reader, named.equals(view) ? trades : at, Map.of()));
        }
        p.change("GRANT USAGE ON SCHEMA t__desk TO " + reader);
        refused("this account may not read " + view + ": ask for access to it. The database says: ERROR: permission denied for"
                + " view trades", () -> through(theirs, reader, trades, Map.of()));
        refused("this account may not read " + function + ": ask for access to it. The database says: ERROR: permission denied"
                + " for function at", () -> through(theirs, reader, at, Map.of()));
    }

    /** A person given what a product shows whole reads on as it grows, with no right given again: by lite, with the model before
     *  and the one after, and by SQL of their own, each column they had in its place. The type that a function's rows are of is
     *  nothing they need a right on. */
    @Test
    void aReaderReadsOnAsAProductGrows_givenNothingAgain() throws Exception {
        Db database = database();
        List<Project> models = grown(database);
        List<Project> theirs = grown(theirs(database));
        Project first = models.getFirst();
        first.load(TRADES);
        first.deploy();
        first.refresh();
        String reader = "ap_reader_" + Long.toHexString(System.nanoTime());
        roles.add(reader);
        first.change("CREATE ROLE " + reader + " LOGIN", "GRANT USAGE ON SCHEMA t__desk TO " + reader);
        for (String point : List.of("trades", "sums", "more", "both")) {
            first.change("GRANT SELECT ON t__desk." + point + " TO " + reader);
            for (String form : List.of("_to", "_as_of", "_to_as_of")) {
                first.change("GRANT EXECUTE ON FUNCTION t__desk." + point + form + " TO " + reader, "REVOKE USAGE ON TYPE t__desk."
                        + point + form + " FROM PUBLIC");
            }
        }
        for (int i = 1; i < models.size(); i++) {
            Map<String, List<String>> had = new java.util.LinkedHashMap<>();
            for (String from : whole(first).keySet()) {
                had.put(from, read(first, reader, UTC, "SELECT * FROM " + from + " ORDER BY 1"));
            }
            models.get(i).deploy();
            for (Map.Entry<String, String> point : whole(first).entrySet()) {
                List<String> before = had.get(point.getKey());
                int columns = before.getFirst().split(",", -1).length;
                assertEquals(before, read(first, reader, UTC, "SELECT * FROM " + point.getKey() + " ORDER BY 1").stream().map(r ->
                        String.join(",", List.of(r.split(",", -1)).subList(0, columns))).toList(), i + " " + point);
                for (Project model : theirs.subList(i - 1, i + 1)) {
                    assertEquals(before.size(), through(model, reader, "|" + point.getValue(), Map.of()).size(), i + " " + point);
                }
            }
        }
    }

    /** What a product gives now, what it gave at a time, and the tables it reads are three things to be given: each account
     *  reads what it was given and no more, and a refusal names what to ask for. A day is asked of a product that shows its
     *  rows' periods by whoever may read it. */
    @Test
    void aProductItsPastAndItsTablesAreEachGivenByThemselves() throws Exception {
        Project p = past("");
        p.deploy();
        String own = "_" + Long.toHexString(System.nanoTime());
        String reader = "ap_reader" + own;
        String asker = "ap_asker" + own;
        String loader = "ap_loader" + own;
        roles.addAll(List.of(reader, asker, loader));
        String forms = p.deployed("last_as_of") + "(TIMESTAMP, TIMESTAMP), " + p.deployed("periods_as_of") + "(TIMESTAMP)";
        p.change("CREATE ROLE " + reader + " LOGIN", "CREATE ROLE " + asker + " LOGIN", "CREATE ROLE " + loader + " LOGIN",
                "GRANT USAGE ON SCHEMA t__desk TO " + reader + ", " + asker, "GRANT SELECT ON " + p.deployed("last") + ", "
                        + p.deployed("periods") + " TO " + reader + ", " + asker, "GRANT EXECUTE ON FUNCTION " + forms + " TO "
                                + asker, "GRANT SELECT ON ALL TABLES IN SCHEMA public TO " + loader);
        Map<String, List<String>> now = Map.of("|#P{t::Desk.last}#", List.of("AAA,150", "BBB,11"),
                of(p, "Known_last.all(%latest)"), List.of("AAA,150", "BBB,11"), of(p, "Held_last.all(%latest)"), List.of("AAA,150",
                        "BBB,11"), of(p, "Held_periods.all(%2026-11-25)"), List.of("AAA,120", "BBB,11"));
        Map<String, List<String>> past = Map.of("|#P{t::Desk.last_as_of(%2026-12-01T00:00:00, %2026-11-25)}#", List.of("AAA,100", "BBB,10"),
                of(p, "Known_last.all(%2026-12-01)"), List.of("AAA,150", "BBB,10"), of(p, "Held_last.all(%2026-11-25)"), List.of(
                        "AAA,120", "BBB,11"), of(p, "Both_last.all(%2026-12-01, %2026-11-25)"), List.of("AAA,100", "BBB,10"), of(p,
                                "Both_periods.all(%2026-12-01, %2026-11-25)"), List.of("AAA,100", "BBB,10"));
        Map<String, List<String>> tables = Map.of("|#I{t::Holdings.HOLDING}#->asOf(%2026-11-25)->select(~[ID, QTY])", List.of(
                "AAA,120", "BBB,11"));
        Project theirs = ofThePast(theirs(p.database), "");
        for (String deployed : List.of("once", "and again")) {
            for (String account : List.of(reader, asker, loader)) {
                boolean itsPast = account.equals(asker);
                for (Map<String, List<String>> asked : List.of(now, past, tables)) {
                    boolean given = asked == tables ? account.equals(loader) : asked == past ? itsPast : !account.equals(loader);
                    for (Map.Entry<String, List<String>> one : asked.entrySet()) {
                        String what = account + " " + deployed + ": " + one.getKey();
                        if (given) {
                            assertEquals(one.getValue(), inOrder(through(theirs, account, one.getKey(), Map.of())), what);
                            continue;
                        }
                        String said = String.valueOf(assertThrows(DataError.class, () -> through(theirs, account, one.getKey(),
                                Map.of()), what).getMessage());
                        String form = one.getKey().contains("periods") ? "periods" : "last";
                        assertTrue(asked == tables ? said.contains("permission denied for table holding")
                                : account.equals(loader) ? said.startsWith("this account may not read t::Desk." + form)
                                        && said.contains("ask for access to it. The database says: ERROR: permission denied for schema t__desk")
                                        : said.startsWith("this account may not read t::Desk." + form + "_as_of (t__desk." + form
                                                + "_as_of(TIMESTAMP") && said.contains("): ask for access to it. The database says: ERROR:"
                                                        + " permission denied for function " + form + "_as_of"), what + "\n" + said);
                    }
                }
            }
            p.deploy();
        }
        // one that was deployed before its past could be asked is as it was, and its past is refused until it is deployed again
        p.change("DROP FUNCTION " + p.deployed("last_as_of"));
        assertEquals(List.of("AAA,150", "BBB,11"), inOrder(through(theirs, asker, "|#P{t::Desk.last}#", Map.of())));
        String before = of(p, "Known_last.all(%2026-12-01)");
        refused("t::Desk.last_as_of (t__desk.last_as_of(TIMESTAMP, TIMESTAMP)) is not there as this model has it: deploy t::On first,"
                + " and read what its answer says of it. The database says: ERROR: function t__desk.last_as_of(",
                () -> through(theirs, asker, before, Map.of()));
    }

    /** The project on {@code database} as whoever signs in reads it. */
    private Project signedIn(Db database) {
        return new Project(theirs(database), FIRST);
    }

    /** {@code database} as whoever signs in reads it. */
    private static Db theirs(Db database) {
        return new Db(database.body().replace("auth: Test;", "auth: UserNamePassword { baseVaultReference:"
                + " 'ITS_'; userNameVaultReference: 'READER'; passwordVaultReference: 'PASSWORD'; };"), "t", null);
    }

    /** {@code query} answered by lite as a server answers it for {@code user}, given {@code values}. */
    private static List<String> through(Project theirs, String user, String query, Map<String, ?> values)
            throws java.io.IOException {
        java.io.StringWriter out = new java.io.StringWriter();
        com.legend.Execution.runOnProjectDatabases(com.legend.Compiler.query(theirs.ctx, query), theirs.deployment(), null, values,
                new com.legend.caller.SignIn.Environment(Map.of("ITS_READER", user, "ITS_PASSWORD", "none is asked")),
                new com.legend.result.Output.Csv(out), new com.legend.base.RunControl());
        return out.toString().lines().skip(1).toList();
    }

    /** A reader whose session writes a date another way reads the text lite answers: the view's text says the digits. The
     *  driver takes no session of another style, so the reader is a function that sets it for its own call. */
    @Test
    void aReaderWhoWritesDatesAnotherWayReadsLitesText() throws Exception {
        Project p = new Project(database(), FIRST);
        p.load(TRADES);
        p.deploy();
        p.change("CREATE FUNCTION t_reader() RETURNS TABLE (theirs text, lites text) LANGUAGE sql SET DateStyle = 'German, DMY'"
                + " AS 'SELECT CAST(day AS VARCHAR), daytext FROM " + p.deployed("trades") + " ORDER BY id'");
        assertEquals(List.of("24.12.2026,2026-12-24", "23.12.2026,2026-12-23", "20.12.2026,2026-12-20"), read(p, UTC,
                "SELECT theirs, lites FROM t_reader()"));
    }

    /** Each reader reads the rows that are theirs, through the view and through the function, with no right on the
     *  table: deployed by one user and read by others, so the text holds no user. The user is the role a session acts
     *  as: one it took with SET ROLE, else the one it signed in as. */
    @Test
    void eachReaderReadsTheirOwnRows() throws Exception {
        String a = "a" + java.util.UUID.randomUUID().toString().substring(0, 7);
        String b = "b" + java.util.UUID.randomUUID().toString().substring(0, 7);
        roles.addAll(List.of(a, b));
        Project p = new Project(database(), ASKING);
        p.load("ID,VENUE,QTY,DAY,PX,SEEN,OK\n1," + a + ",1,2026-12-24,1,2026-12-24 10:00:00,true\n2," + b
                + ",2,2026-12-24,1,2026-12-24 10:00:00,true\n3," + a + ",3,2026-12-24,1,2026-12-24 10:00:00,true\n");
        p.deploy();
        String upTo = p.deployed("mine_up_to") + "(BIGINT)";
        p.change("CREATE ROLE " + a + " LOGIN", "CREATE ROLE " + b + " LOGIN", "GRANT USAGE ON SCHEMA t__desk TO " + a + ", "
                + b, "GRANT SELECT ON " + p.deployed("mine") + " TO " + a + ", " + b, "GRANT EXECUTE ON FUNCTION " + upTo
                        + " TO " + a + ", " + b, "GRANT " + b + " TO " + a);
        String view = "SELECT CAST(id AS VARCHAR) FROM " + p.deployed("mine") + " ORDER BY 1";
        String function = "SELECT CAST(id AS VARCHAR) FROM " + called(p.deployed("mine_up_to"), "2") + " ORDER BY 1";
        assertEquals(List.of("1", "3"), read(p, a, UTC, view));
        assertEquals(List.of("1"), read(p, a, UTC, function));
        assertEquals(List.of("2"), read(p, b, UTC, view));
        assertEquals(List.of("2"), read(p, b, UTC, function));
        refused("permission denied for table trade", () -> read(p, a, UTC, "SELECT id FROM public.trade"));
        // the one who deployed them has no row of that name
        assertEquals(List.of(), read(p, "postgres", UTC, view));
        // a role taken, and a session made another user's by one who may
        assertEquals(List.of("2"), read(p, a, UTC, List.of("SET ROLE " + b), view));
        assertEquals(List.of("2"), read(p, a, UTC, List.of("SET ROLE " + b), function));
        refused("permission denied to set role", () -> read(p, b, UTC, List.of("SET ROLE " + a), view));
        assertEquals(List.of("1", "3"), read(p, "postgres", UTC, List.of("SET SESSION AUTHORIZATION " + a), view));
        assertEquals(List.of("1"), read(p, "postgres", UTC, List.of("SET SESSION AUTHORIZATION " + a), function));
        assertEquals(List.of("2"), read(p, "postgres", UTC, List.of("SET SESSION AUTHORIZATION " + a, "SET ROLE " + b), view));
        assertEquals(List.of("2"), read(p, "postgres", UTC, List.of("SET SESSION AUTHORIZATION " + a, "SET ROLE " + b),
                function));
        // the view lets no reader's own function see the rows it hides
        assertEquals(List.of("{security_barrier=true}"), read(p, UTC, "SELECT CAST(c.reloptions AS VARCHAR) FROM pg_class c"
                + " JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 't__desk' AND c.relname = 'mine'"));
    }

    /** A desk's rows for those a table says are on it: the text asks who reads it in a query inside another, and the view
     *  and the function are each reader's own there too, the view as the kind that hides what it leaves out. */
    @Test
    void eachReaderReadsTheRowsOfTheirDesks() throws Exception {
        String a = "a" + java.util.UUID.randomUUID().toString().substring(0, 7);
        String b = "b" + java.util.UUID.randomUUID().toString().substring(0, 7);
        roles.addAll(List.of(a, b));
        String mine = MARK + "->filter(m|($m.KEY == currentUserId()) && ($m.SECTOR == $f.DESK))";
        Map<String, String> filters = Map.of("counted", mine + "->size() > 0", "some", mine + "->isNotEmpty()", "within",
                "$f.DESK->in(" + MARK + "->filter(m|$m.KEY == currentUserId())->select(~[SECTOR]))");
        List<String> points = new ArrayList<>();
        filters.forEach((name, filter) -> {
            points.add(name + ": LH(|" + FILL + "->filter(f|" + filter + ")->select(~[ID]))");
            points.add(name + "_up_to: LH(n: Integer[1]|" + FILL + "->filter(f|(" + filter + ") && ($f.ID <= $n))->select(~[ID]))");
        });
        Project p = new Project(database(), String.join(", ", points));
        p.load("Fills", "FILL", FILLS);
        p.load("Marks", "MARK", "NO,KEY,MARKED,PRICE,SECTOR\n1," + a + ",,,A\n2," + b + ",,,B\n3," + b + ",,,C\n4,,,,A\n");
        p.deploy();
        p.change("CREATE ROLE " + a + " LOGIN", "CREATE ROLE " + b + " LOGIN", "GRANT USAGE ON SCHEMA t__desk TO " + a + ", " + b,
                "GRANT SELECT ON ALL TABLES IN SCHEMA t__desk TO " + a + ", " + b, "GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA t__desk TO "
                        + a + ", " + b);
        for (String name : filters.keySet()) {
            String view = "SELECT CAST(id AS VARCHAR) FROM " + p.deployed(name) + " ORDER BY 1";
            String function = "SELECT CAST(id AS VARCHAR) FROM " + called(p.deployed(name + "_up_to"), "5") + " ORDER BY 1";
            assertEquals(List.of("1", "2", "3", "4"), read(p, a, UTC, view), name);
            assertEquals(List.of("1", "2", "3", "4"), read(p, a, UTC, function), name);
            assertEquals(List.of("5", "6", "7", "8", "9"), read(p, b, UTC, view), name);
            assertEquals(List.of("5"), read(p, b, UTC, function), name);
            assertEquals(List.of(), read(p, "postgres", UTC, view), name);
            assertEquals(List.of("{security_barrier=true}"), read(p, UTC, "SELECT CAST(c.reloptions AS VARCHAR) FROM pg_class c"
                    + " JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 't__desk' AND c.relname = '" + name + "'"));
        }
    }

    private static void refused(String words, org.junit.jupiter.api.function.Executable read) {
        String said = String.valueOf(assertThrows(DataError.class, read).getMessage());
        assertTrue(said.contains(words), said);
    }
}
