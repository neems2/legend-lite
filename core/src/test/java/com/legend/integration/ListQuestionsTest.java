// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static com.legend.testbackend.Fixture.cells;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.Compiler;
import com.legend.error.NotImplementedException;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a query asks of the things a person has several of, or may have none of, is asked of all of that person's
 *  together: one answer for each person, whatever steps the list is made by (the register's {@code question-of-a-list}).
 *  Every expected answer is Pure's, worked out by hand from {@link #ROWS}. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ListQuestionsTest {

    private static final String MODEL = """
            Class m::P { id: Integer[1]; n: String[1]; nick: String[0..1]; age: Integer[1]; home: m::H[0..1]; }
            Class m::H { city: String[1]; }
            Class m::R { nm: String[1]; }
            Class m::Pet { pn: String[1]; w: Integer[1]; }
            Class m::T { t: String[1]; note: String[0..1]; }
            Association m::Boss { boss: m::P[0..1]; staff: m::P[*]; }
            Association m::Pets { pets: m::Pet[*]; owner: m::P[0..1]; }
            Association m::Tags { tags: m::T[*]; of: m::P[0..1]; }
            Association m::Rooms { rooms: m::R[*]; in: m::H[0..1]; }
            ###Relational
            Database m::DB
            (
                Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), NICK VARCHAR(20), AGE INTEGER, BOSS INTEGER, CITY VARCHAR(20), HID INTEGER)
                Table PET (ID INTEGER PRIMARY KEY, PID INTEGER, PN VARCHAR(20), W INTEGER)
                Table TAGS (ID INTEGER PRIMARY KEY, PID INTEGER, T VARCHAR(20), NOTE VARCHAR(20))
                Table ROOM (ID INTEGER PRIMARY KEY, HID INTEGER, NM VARCHAR(20))
                Join Boss (PERSON.BOSS = {target}.ID)
                Join Staff (PERSON.ID = {target}.BOSS)
                Join Pets (PERSON.ID = PET.PID)
                Join Tags (PERSON.ID = TAGS.PID)
                Join Rooms (PERSON.HID = ROOM.HID)
            )
            ###Mapping
            Mapping m::M
            (
                *m::P: Relational
                {
                    ~mainTable [m::DB] PERSON
                    id: [m::DB] PERSON.ID, n: [m::DB] PERSON.NAME, nick: [m::DB] PERSON.NICK, age: [m::DB] PERSON.AGE,
                    home ( city: [m::DB] PERSON.CITY, rooms: [m::DB] @Rooms ),
                    boss: [m::DB] @Boss, staff: [m::DB] @Staff, pets: [m::DB] @Pets, tags: [m::DB] @Tags
                }
                *m::Pet: Relational { ~mainTable [m::DB] PET pn: [m::DB] PET.PN, w: [m::DB] PET.W }
                *m::T: Relational { ~mainTable [m::DB] TAGS t: [m::DB] TAGS.T, note: [m::DB] TAGS.NOTE }
                *m::R: Relational { ~mainTable [m::DB] ROOM nm: [m::DB] ROOM.NM }
            )
            ###Connection
            RelationalDatabaseConnection m::Conn { store: m::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime m::RT { mappings: [m::M]; connections: [m::DB: [c: m::Conn]]; }
            """;

    /** The same, each step that is an association's end mapped by the association, and not by the class. */
    private static final String ASSOCIATED = MODEL
            .replaceAll(",\\s*boss: \\[m::DB] @Boss, .*@Tags", "")
            .replace("*m::Pet: Relational",
                    "m::Boss: Relational { AssociationMapping ( boss: [m::DB] @Boss, staff: [m::DB] @Staff ) }\n"
                    + "m::Pets: Relational { AssociationMapping ( pets: [m::DB] @Pets, owner: [m::DB] @Pets ) }\n"
                    + "m::Tags: Relational { AssociationMapping ( tags: [m::DB] @Tags, of: [m::DB] @Tags ) }\n"
                    + "*m::Pet: Relational");

    /** Ann has no nick and no boss, and her tag x no note; Cid has no pets, and Dan two pets of one name; Bob's boss is
     *  Ann, Cid's and Dan's Bob. */
    private static final Map<String, List<List<String>>> ROWS = Map.of(
            "PERSON", List.of(cells(1, "Ann", null, 30, null, "a", 10), cells(2, "Bob", "bo", 40, 1, "b", 20),
                    cells(3, "Cid", "ci", 50, 2, "a", 30), cells(4, "Dan", "da", 20, 2, "b", null)),
            "PET", List.of(cells(1, 1, "rex", 5), cells(2, 1, "tom", 2), cells(3, 1, "zed", 9), cells(4, 2, "kit", 4),
                    cells(5, 4, "kit", 4), cells(6, 4, "kit", 4)),
            "TAGS", List.of(cells(1, 1, "x", null), cells(2, 1, "y", "l"), cells(3, 2, "z", "k")),
            "ROOM", List.of(cells(1, 10, "hall"), cells(2, 10, "loft"), cells(3, 20, "den")));

    /** Those, and a second pet of Bob's, two tags of Dan's and one of Cid's: the people Bob is the boss of have several
     *  of each. */
    private static final Map<String, List<List<String>>> MORE = Map.of("PERSON", ROWS.get("PERSON"),
            "PET", with("PET", cells(7, 2, "max", 7)),
            "TAGS", with("TAGS", cells(4, 4, "x", null), cells(5, 4, "q", null), cells(6, 3, "x", null)),
            "ROOM", ROWS.get("ROOM"));

    private static Sessions.Session connection;
    private static Sessions.Session several;

    @BeforeAll
    static void rows() {
        connection = holding(ROWS);
        several = holding(MORE);
    }

    private static Sessions.Session holding(Map<String, List<List<String>>> rows) {
        Sessions.Session session = LaneFloor.backend().openSession();
        try (Fixture st = Fixture.on(session)) {
            st.seed(Compiler.parseModel(MODEL).elements(), rows);
        }
        return session;
    }

    @SafeVarargs
    private static List<List<String>> with(String table, List<String>... more) {
        List<List<String>> all = new ArrayList<>(ROWS.get(table));
        all.addAll(List.of(more));
        return all;
    }

    @AfterAll
    static void close() {
        connection.close();
        several.close();
    }

    // ---- a step that picks some of a list picks them for each person ----

    @Test
    void theFirstOfWhatAFilterLeaves() {
        List<String> pets = each("$x.pets->filter(t|$t.pn != 'rex')->first().pn");
        assertEquals(4, pets.size(), () -> "one answer a person: " + pets);
        assertTrue(List.of("Ann tom", "Ann zed").contains(pets.get(0)), pets::toString);
        assertEquals(List.of("Bob kit", "Cid null", "Dan kit"), pets.subList(1, 4));
    }

    @Test
    void theFirstOfAPersonsPets() {
        List<String> pets = each("$x.pets->first().pn");
        assertEquals(4, pets.size(), () -> "one answer a person: " + pets);
        assertEquals(List.of("Bob kit", "Cid null", "Dan kit"), pets.subList(1, 4));
    }

    @Test
    void theFirstOfTheirNames() {
        List<String> pets = each("$x.pets.pn->first()");
        assertEquals(4, pets.size(), () -> "one answer a person: " + pets);
        assertEquals(List.of("Bob kit", "Cid null", "Dan kit"), pets.subList(1, 4));
    }

    @Test
    void takingOneTakesOneOfEachPersons() {
        for (String one : List.of("take(1)", "take(1)->distinct()", "first()->distinct()", "take(1)->sort()")) {
            assertEquals(List.of("Ann x", "Bob z", "Cid null", "Dan null"), each("$x.tags.t->sort()->" + one), one);
        }
    }

    @Test
    void allButTheFirstIsNoneOfOne() {
        assertEquals(List.of("Ann false", "Bob true", "Cid true", "Dan false"),
                each("$x.pets.pn->sort()->tail()->isEmpty()"));
        assertEquals(List.of("Ann false", "Bob true", "Cid true", "Dan false"),
                each("$x.pets.pn->sort()->init()->isEmpty()"));
    }

    @Test
    void theValueOfTheFirstObjectAlsoWhereItHasNone() {
        assertEquals(List.of("Ann null", "Bob k", "Cid null", "Dan null"),
                each("$x.tags->sortBy(t|$t.t)->first().note"));
        assertEquals(List.of("Ann l", "Bob k", "Cid null", "Dan null"),
                each("$x.tags->sortByReversed(t|$t.t)->take(1).note"));
        assertEquals(List.of("Ann true", "Bob false", "Cid true", "Dan true"),
                each("$x.tags->sortBy(t|$t.t)->first().note->isEmpty()"));
        assertEquals(List.of("Ann false", "Bob false", "Cid true", "Dan true"),
                each("$x.tags->sortBy(t|$t.t)->first()->isEmpty()"));
    }

    @Test
    void theValuesOfTheFirstObjectAreOneObjects() {
        for (String first : List.of("$x.pets->first()", "$x.pets->filter(p|$p.pn != 'rex')->first()",
                "$x.pets->sortBy(p|$p.w)->first()", "$x.pets->filter(p|$p.w + $x.age > 0)->first()")) {
            List<String> pets = each(first + ".pn->toOne() + '/' + " + first + ".w->toOne()->toString()");
            assertEquals(4, pets.size(), () -> first + ": " + pets);
            assertTrue(List.of("Ann rex/5", "Ann tom/2", "Ann zed/9").contains(pets.get(0)), pets::toString);
            assertEquals(List.of("Bob kit/4", "Dan kit/4"), List.of(pets.get(1), pets.get(3)));
        }
        assertEquals(List.of(), kept("$x.pets->first().pn == 'rex' && $x.pets->first().w == 2"));
    }

    @Test
    void theFirstOfWhatAnotherTableSaysToKeep() {
        assertEquals(List.of("Ann null", "Bob Cid", "Cid null", "Dan null"),
                each("$x.staff->filter(s|$s.boss.boss.n == 'Ann')->sortBy(s|$s.n)->first().n"));
        assertEquals(List.of("Ann null", "Bob Ann", "Cid null", "Dan null"),
                each("$x.staff->filter(s|$s.boss.boss.n == 'Ann')->first().boss.boss.n"));
    }

    @Test
    void someOfAPersonsPets() {
        assertEquals(List.of("Ann rex,tom", "Bob kit", "Cid ", "Dan kit,kit"),
                each("$x.pets.pn->sort()->take(2)->joinStrings(',')"));
        assertEquals(List.of("Ann tom,zed", "Bob ", "Cid ", "Dan kit"),
                each("$x.pets.pn->sort()->tail()->joinStrings(',')"));
        assertEquals(List.of("Ann rex,tom", "Bob ", "Cid ", "Dan kit"),
                each("$x.pets.pn->sort()->init()->joinStrings(',')"));
        assertEquals(List.of("Ann zed,tom,rex", "Bob kit", "Cid ", "Dan kit,kit"),
                each("$x.pets.pn->sort()->reverse()->joinStrings(',')"));
        assertEquals(List.of("Ann 2", "Bob 0", "Cid 0", "Dan 1"), each("$x.pets.pn->init()->size()"));
        assertEquals(List.of("Ann 2", "Bob 0", "Cid 0", "Dan 1"), each("$x.pets->tail()->size()"));
    }

    /** A row each, some of a list or a list without its repeats would be joined whole: refused, not answered so. */
    @Test
    void someOfAListIsNotARowEachYet() {
        for (String some : List.of("$x.pets.pn->distinct()", "$x.pets.pn->sort()->take(2)", "$x.pets.pn->sort()->drop(1)",
                "$x.pets.pn->sort()->tail()", "$x.pets.pn->sort()->init()", "$x.pets->take(2).pn",
                "$x.pets->distinct().pn", "$x.staff.boss->distinct().n", "$x.pets->distinct()->map(t|1)",
                "$x.tags.t->concatenate('z')", "$x.tags.t->concatenate($x.pets.pn)",
                "if($x.id > 1, |$x.pets.pn, |$x.boss.pets.pn)->concatenate('z')",
                "$x.pets.pn->concatenate(if($x.id > 1, |$x.pets.pn, |$x.boss.pets.pn))",
                "$x.pets.pn->concatenate($x.pets->filter(q|$q.w > 3).pn)",
                "$x.nick->map(n|$x.pets.pn)->concatenate($x.nick)",
                "$x.boss->map(b|$b.pets.pn)->concatenate($x.nick)", "$x.pets.pn->map(n|$x.tags.t->concatenate('z'))",
                "$x.pets.pn->map(n|$x.tags.t->concatenate($x.pets.pn))", "$x.pets.pn->map(n|$x.tags.t->distinct())",
                "$x.pets.pn->map(n|$x.pets.pn->distinct())")) {
            for (String model : List.of(MODEL, ASSOCIATED)) {
                assertThrows(NotImplementedException.class, () -> each(some, model, several), some);
            }
        }
        assertEquals(List.of("Ann 3", "Bob 1", "Cid 0", "Dan 1"), each("$x.pets.pn->distinct()->size()"));
    }

    @Test
    void petsOfOneNameAreStillTwoPets() {
        assertEquals(List.of("Ann 3", "Bob 1", "Cid 0", "Dan 2"), each("$x.pets->distinct()->size()"));
        assertEquals(List.of("Ann rex,tom,zed", "Bob kit", "Cid null", "Dan kit,kit"),
                each("$x.pets->distinct().pn->sort()->joinStrings(',')"));
    }

    @Test
    void oneBossOfTwoPeopleIsOnePerson() {
        assertEquals(List.of("Ann 1", "Bob 1", "Cid 0", "Dan 0"), each("$x.staff.boss->distinct()->size()"));
        assertEquals(List.of("Ann Ann", "Bob Bob", "Cid null", "Dan null"),
                each("$x.staff.boss->distinct().n->joinStrings(',')"));
        assertEquals(List.of("Ann", "Bob"), kept("$x.staff.boss->distinct().n->size() == 1"));
    }

    @Test
    void theFirstOfAListWithoutItsRepeats() {
        assertEquals(each("$x.pets->first().pn"), each("$x.pets->distinct()->first().pn"));
        assertEquals(List.of("Ann tom", "Bob kit", "Cid null", "Dan kit"),
                each("$x.pets->distinct()->sortBy(p|$p.w)->take(1).pn"));
    }

    // ---- a list that is there only for some ----

    @Test
    void aListReadBehindAFilteredObject() {
        assertEquals(List.of("Ann null", "Bob null", "Cid den", "Dan den"),
                each("$x.boss.home->filter(h|$h.city != 'a').rooms.nm"));
    }

    @Test
    void aListOfThePersonWhereAFilterKeepsThem() {
        assertEquals(List.of("Ann null", "Bob z", "Cid null", "Dan null"),
                each("$x->filter(y|$y.age > 35).tags.t"));
        assertEquals(List.of("Ann 0", "Bob 1", "Cid 0", "Dan 0"),
                each("$x->filter(y|$y.age > 35).tags.t->size()"));
    }

    @Test
    void aListOneBranchOfAnIfGives() {
        assertEquals(List.of("Ann true", "Bob false", "Cid true", "Dan false"),
                each("if($x.id > 1, |$x.pets.pn, |[])->isEmpty()"));
    }

    @Test
    void aListOnEitherSideOfAnIf() {
        assertEquals(List.of("Ann x", "Ann y", "Bob kit", "Cid null", "Dan kit", "Dan kit"),
                each("if($x.id > 1, |$x.pets.pn, |$x.tags.t)"));
        assertEquals(List.of("Ann 2", "Bob 1", "Cid 0", "Dan 2"),
                each("if($x.id > 1, |$x.pets.pn, |$x.tags.t)->size()"));
        assertEquals(List.of("Ann"), kept("if($x.id > 1, |$x.pets.pn, |$x.tags.t) == 'x'"));
        assertEquals(List.of("Ann rex", "Ann tom", "Ann zed", "Bob kit", "Cid null", "Dan kit", "Dan kit"),
                each("if(true, |$x.pets.pn, |$x.tags.t)"));
        assertEquals(List.of("Ann 5", "Ann 9", "Ann 2", "Bob kit", "Cid null", "Dan kit", "Dan kit").stream().sorted().toList(),
                each("if($x.id == 1, |$x.pets.w->map(w|$w->toString()), |$x.pets.pn)"));
    }

    @Test
    void oneValueOrAList() {
        assertEquals(List.of("Ann none", "Bob kit", "Cid null", "Dan kit", "Dan kit"),
                each("if($x.id == 1, |'none', |$x.pets.pn)"));
        assertEquals(List.of("Ann rex", "Ann tom", "Ann zed", "Bob kit", "Cid none", "Dan kit", "Dan kit"),
                each("if($x.pets->isEmpty(), |'none', |$x.pets.pn)"));
        assertEquals(List.of("Ann rex", "Ann tom", "Ann zed", "Bob kit", "Cid none", "Dan kit", "Dan kit"),
                each("if($x.pets->isNotEmpty(), |$x.pets.pn, |'none')"));
    }

    @Test
    void aListWhereAnotherHasSome() {
        assertEquals(List.of("Ann null", "Bob z", "Cid null", "Dan null"),
                each("if($x.pets->size() == 1, |$x.tags.t, |[])"));
    }

    @Test
    void aListForEachNickThereIs() {
        assertEquals(List.of("Ann false", "Bob true", "Cid false", "Dan false"),
                each("$x.nick->map(n|$x.tags.t)->isNotEmpty()"));
    }

    /** An {@code if} between two lists, inside what is asked or shown. */
    @Test
    void anIfWithinAnotherFunction() {
        assertEquals(List.of("Ann false", "Bob true", "Cid false", "Dan true"),
                each("$x.nick->map(n|if($x.id > 1, |$x.pets.pn, |$x.boss.pets.pn))->isNotEmpty()"));
        assertEquals(List.of("Ann null", "Bob kit", "Cid null", "Dan kit", "Dan kit"),
                each("$x.nick->map(n|if($x.id > 1, |$x.pets.pn, |$x.boss.pets.pn))"));
        assertEquals(List.of("Ann 3", "Bob 2", "Cid 0", "Dan 4"),
                each("$x.pets.pn->concatenate(if($x.id > 1, |$x.pets.pn, |$x.boss.pets.pn))->size()"));
        assertEquals(List.of("Ann false", "Bob true", "Cid true", "Dan false"),
                each("if($x.pets->size() > 1, |$x.pets.pn->concatenate('kit'), |[])->isEmpty()"));
    }

    @Test
    void aListForTheBossThereIs() {
        assertEquals(List.of("Ann null", "Bob x", "Bob y", "Cid kit", "Dan kit"),
                each("$x.boss->map(b|if($b.id > 1, |$b.pets.pn, |$b.tags.t))"));
        assertEquals(List.of("Ann 0", "Bob 2", "Cid 1", "Dan 1"),
                each("$x.boss->map(b|if($b.id > 1, |$b.pets.pn, |$b.tags.t))->size()"));
        assertEquals(List.of("Ann null", "Bob x", "Bob y", "Cid kit", "Dan kit"),
                each("$x.boss->filter(b|$b.id > 0)->map(b|if($b.id > 1, |$b.pets.pn, |$b.tags.t))"));
        assertEquals(List.of("Ann null", "Bob kit", "Cid null", "Dan kit", "Dan kit"), each("$x.boss->map(b|$x.pets.pn)"));
        assertEquals(List.of("Ann 0", "Bob 1", "Cid 0", "Dan 2"), each("$x.boss->map(b|$x.pets.pn)->size()"));
    }

    /** An {@code if} between two lists for each of several people, the row or each of them saying which. */
    @Test
    void anIfBetweenTwoListsOfEachOfThem() {
        assertEquals(List.of("Ann 1", "Bob 2", "Cid 0", "Dan 0"),
                each("$x.staff->map(s|if($s.id > 3, |$s.pets.pn, |$s.tags.t))->size()"));
        assertEquals(List.of("kit", "kit", "kit", "x", "y"),
                values("|m::P.all()->map(x|if($x.id > 1, |$x.pets.pn, |$x.tags.t))", connection));
        assertEquals("[[5]]", answer("m::P.all()->map(x|if($x.id > 1, |$x.pets.pn, |$x.tags.t))->size()"));
        assertEquals(List.of("Ann", "one"),
                values("|m::P.all()->map(x|if($x.id == 1, |'one', |$x.boss->filter(b|$b.id == 1).n))", connection));
    }

    /** A step read plain and filtered: a filter of the step after it, on what the plain one reads. */
    @Test
    void aFilterBehindAFilterReadsThePerson() {
        assertEquals(List.of("Ann null", "Bob null", "Cid kit", "Dan kit"),
                each("$x.boss->filter(b|$b.id > 0).pets->filter(q|$x.boss.nick->isNotEmpty()).pn"));
        assertEquals(List.of("Ann null", "Bob null", "Cid null", "Dan null"),
                each("$x.boss->filter(b|$b.id > 0).pets->filter(q|$x.boss.nick == $q.pn).pn"));
    }

    /** The people a query comes to by a step of its own: what follows is of each of them, as of any other. */
    @Test
    void aListOfEachOfThoseAStepLeadsTo() {
        List<String> ofThoseOver35 = List.of("z", "z");
        for (String over35 : List.of("map(c|$c.tags->filter(t|$c.age > 35).t)", "map(c|$c->filter(y|$y.age > 35).tags.t)",
                "map(c|if($c.age > 35, |$c.tags.t, |[]))")) {
            assertEquals(ofThoseOver35, values("|m::P.all().boss->" + over35, several), over35);
        }
        assertEquals(List.of("Ann null", "Bob z", "Bob z", "null null"),
                values("|m::P.all().boss->project(~[n: c|$c.n, r: c|$c.tags->filter(t|$c.age > 35).t])", several));
        assertEquals(List.of("Cid", "Dan", "q", "q", "x", "x", "x", "x"),
                values("|m::P.all().boss->map(x|$x.staff->map(v|if($x.age > 35, |$v.tags.t, |$v.staff.n)))", several));
        assertEquals(List.of("kit", "kit"),
                values("|m::P.all().staff->map(x|$x.staff->filter(v|$x.id > 1)->map(w|$w.pets.pn))", several));
    }

    /** A condition of the person alone may keep what any step leads to; one of what the step before leads to, too, only
     *  that step's own. */
    @Test
    void aConditionOfThePersonTwoStepsDown() {
        assertThrows(NotImplementedException.class, () -> values(
                "|m::P.all().boss->map(x|$x.boss->map(v|$v.pets->filter(w|$x.nick->isNotEmpty()).pn))", several));
    }

    @Test
    void theBossOfThoseAFilterKeeps() {
        assertEquals(List.of("Ann null", "Bob null", "Cid z", "Dan z"),
                each("$x->filter(y|$y.n != 'Ann').boss->map(b|if($b.age > 35, |$b.tags.t, |[]))", several));
        assertEquals(List.of("Ann 0", "Bob 0", "Cid 1", "Dan 1"),
                each("$x->filter(y|$y.n != 'Ann').boss->map(b|if($b.age > 35, |$b.tags.t, |[]))->size()", several));
        assertEquals(List.of("Ann null", "Bob x", "Bob y", "Cid z", "Dan z"),
                each("$x->filter(y|$y.n != 'Ann').boss->map(b|$b.tags.t)", several));
    }

    /** One of two lists of the boss of each of the person's staff, a function within a function. */
    @Test
    void oneOfTwoListsWithinTwoFunctions() {
        String either = "$x.staff->map(s|$s.boss->map(b|if($b.id > 1, |$b.pets.pn, |$b.tags.t)))";
        for (String model : List.of(MODEL, ASSOCIATED)) {
            assertEquals(List.of("Ann x", "Ann y", "Bob kit", "Bob kit", "Bob max", "Bob max", "Cid null", "Dan null"),
                    each(either, model, several));
            assertEquals(List.of("Ann 2", "Bob 4", "Cid 0", "Dan 0"), each(either + "->size()", model, several));
        }
    }

    /** Some of one value, sorted or cut, is that value or none, and none of its letters. */
    @Test
    void someOfOneNick() {
        for (String some : List.of("take(2)", "sort()", "distinct()", "slice(0, 3)")) {
            assertEquals(List.of("Ann 0", "Bob 0", "Cid 1", "Dan 1"), each("$x.boss.nick->" + some + "->size()", several),
                    some);
        }
        assertEquals(List.of("Ann false", "Bob false", "Cid false", "Dan false"),
                each("$x.boss->map(b|['kit']->filter(v|$v != 'kit'))->contains('kit')", several));
    }

    /** Queries drawn at random, each with Pure's answer, which a model of these functions apart from lite worked out
     *  from {@link #ROWS}; one starting {@code ?} is a condition of the person. */
    @Test
    void queriesDrawnAtRandom() throws IOException {
        assertDrawn("/list-questions/drawn.txt");
    }

    /** The drawn queries whose SQL holds a list in one value. */
    @Test
    void queriesDrawnAtRandomWithAListHeld() throws IOException {
        assertDrawn("/list-questions/drawn-held-as-lists.txt");
    }

    /** Queries over the people's own people and what those have, each a chain of steps with filters, sorts and
     *  {@code distinct()}; one starting {@code |} is a whole query. */
    @Test
    void queriesOverObjectsDrawnAtRandom() throws IOException {
        assertDrawn("/list-questions/drawn-of-objects.txt", MODEL, several);
    }

    @Test
    void queriesOverObjectsOfAnAssociationDrawnAtRandom() throws IOException {
        assertDrawn("/list-questions/drawn-of-objects.txt", ASSOCIATED, several);
    }

    /** A condition of the person, or of whom a step leads to, on what the steps after it lead to. */
    @Test
    void aConditionOfWhomAnAssociationLeadsTo() {
        assertEquals(List.of("Ann kit", "Ann max", "Bob kit", "Bob kit", "Cid null", "Dan null"),
                each("$x.staff.pets->filter(p|$x.id < $p.w).pn", ASSOCIATED, several));
        assertEquals(List.of("Ann null", "Bob rex", "Bob tom", "Bob zed", "Cid kit", "Cid max", "Dan null"),
                each("$x.boss.pets->filter(p|$x.age > 35).pn", ASSOCIATED, several));
        assertEquals(List.of("Ann null", "Bob null", "Cid kit", "Cid max", "Dan kit", "Dan max"),
                each("$x.boss->map(b|$b.pets->filter(p|$b.n != 'Ann').pn)", ASSOCIATED, several));
        for (String ofTwo : List.of("$x.boss->map(b|$b.pets->filter(p|$b.age > $x.age).pn)",
                "$x.boss->map(b|$b.staff->map(s|$s.pets->filter(p|$b.age > 35).pn))")) {
            assertThrows(NotImplementedException.class, () -> each(ofTwo, ASSOCIATED, several), ofTwo);
            assertThrows(NotImplementedException.class, () -> each(ofTwo, several), ofTwo);
        }
    }

    private static void assertDrawn(String file) throws IOException {
        assertDrawn(file, MODEL, connection);
    }

    private static void assertDrawn(String file, String model, Sessions.Session on) throws IOException {
        List<String> wrong = new ArrayList<>();
        List<RuntimeException> refused = new ArrayList<>();
        try (var in = Objects.requireNonNull(ListQuestionsTest.class.getResourceAsStream(file))) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                String[] drawn = line.split(" => ", -1);
                String answer;
                try {
                    answer = String.join(", ", drawn[0].startsWith("?") ? kept(drawn[0].substring(1), model, on)
                            : drawn[0].startsWith("|") ? values(drawn[0], model, on) : each(drawn[0], model, on));
                } catch (RuntimeException e) {
                    answer = e.toString();
                    refused.add(e);
                }
                if (!answer.equals(drawn[1])) {
                    wrong.add(line + "\n    " + answer);
                }
            }
        }
        if (!refused.isEmpty() && refused.size() == wrong.size()) {
            throw refused.get(0);   // none is wrong: what this database does not write yet
        }
        assertEquals(List.of(), wrong, () -> String.join("\n", wrong));
    }

    @Test
    void valuesPutBesideAList() {
        assertEquals(List.of("Ann x,y,z", "Bob z,z", "Cid z", "Dan z"),
                each("$x.tags.t->concatenate('z')->joinStrings(',')"));
        assertEquals(List.of("Ann x,y", "Bob bo,z", "Cid ci", "Dan da"),
                each("$x.nick->concatenate($x.tags.t)->joinStrings(',')"));
        assertEquals(List.of("Ann 17", "Bob 5", "Cid 1", "Dan 9"), each("$x.pets.w->concatenate(1)->sum()"));
    }

    // ---- nobody's list is a list with nothing in it, not an unknown ----

    @Test
    void whetherAnyOfNoTagsIsX() {
        assertEquals(List.of("Ann true", "Bob false", "Cid false", "Dan false"),
                each("$x.tags.t->map(t|$t == 'x')->or()"));
        assertEquals(List.of("Ann false", "Bob false", "Cid true", "Dan true"),
                each("$x.tags.t->map(t|$t == 'x')->and()"));
        assertEquals("[[false]]", answer("m::P.all()->filter(x|$x.id > 9)->map(x|$x.id > 1)->or()"));
    }

    @Test
    void nobodysPetIsNotRex() {
        List<String> everyone = List.of("Ann", "Bob", "Cid", "Dan");
        assertEquals(everyone, kept("!($x.pets->filter(t|$t.w > 100).pn == 'rex')"));
        assertEquals(everyone, kept("$x.pets->filter(t|$t.w > 100).pn != 'rex'"));
        assertEquals(kept("!($x.pets.pn == 'rex')"), kept("($x.pets.pn == 'rex') == false"));
        assertTrue(kept("($x.pets.pn == 'rex') == false").contains("Cid"));
        for (String chain : List.of("$x.boss->filter(b|$b.id > 100).pets->filter(q|$q.w > 3).pn",
                "$x.boss->filter(b|$b.id > 0).pets->filter(q|$q.w > 100).pn",
                "$x.staff->filter(b|$b.id > 100).pets->filter(q|$q.w > 3).pn")) {
            assertEquals(everyone, kept(chain + " != 'rex'"), chain);
            assertEquals(everyone, kept("!(" + chain + " == 'rex')"), chain);
            assertEquals(everyone, kept("(" + chain + " == 'rex') == false"), chain);
        }
    }

    @Test
    void theirBossOfThreePetsIsThirty() {
        assertEquals(List.of("Bob"), kept("$x.boss->filter(b|$b.pets->size() > 1).age == 30"));
        assertEquals(List.of("Bob"), kept("$x.staff->filter(s|$s.pets->isEmpty()).n == 'Cid'"));
    }

    @Test
    void theNicksOfPeopleWithoutOneAreNone() {
        assertEquals("[[true]]", answer("m::P.all()->filter(x|$x.nick->isEmpty()).nick->isEmpty()"));
        assertEquals("[[true]]", answer("m::P.all()->filter(x|$x.id == 3).pets->isEmpty()"));
        assertEquals("[[false]]", answer("m::P.all()->filter(x|$x.id == 1).pets->isEmpty()"));
    }

    // (what a sum of nothing is over tables is legend-engine's null, not Pure's 0)
    @Test
    void theirWeightsTogether() {
        assertEquals(List.of("Ann 16", "Bob 4", "Cid null", "Dan 8"), each("$x.pets.w->sum()"));
    }

    /** What {@code value} is of each person, a row a line, by name. */
    private static List<String> each(String value) {
        return each(value, connection);
    }

    private static List<String> each(String value, Sessions.Session on) {
        return each(value, MODEL, on);
    }

    private static List<String> each(String value, String model, Sessions.Session on) {
        return Lean.run(model, "|m::P.all()->project(~[n: x|$x.n, r: x|" + value + "])", "m::RT", on).rows()
                .stream().map(r -> r.get(0) + " " + r.get(1)).sorted().toList();
    }

    /** The people {@code condition} holds of, by name. */
    private static List<String> kept(String condition) {
        return kept(condition, MODEL, connection);
    }

    private static List<String> values(String query, Sessions.Session on) {
        return values(query, MODEL, on);
    }

    private static List<String> values(String query, String model, Sessions.Session on) {
        return Lean.run(model, query, "m::RT", on).rows().stream()
                .map(r -> r.stream().map(v -> String.valueOf(v)).collect(Collectors.joining(" "))).sorted().toList();
    }

    private static List<String> kept(String condition, String model, Sessions.Session on) {
        return Lean.run(model, "|m::P.all()->filter(x|" + condition + ")->project(~[n: x|$x.n])", "m::RT", on)
                .rows().stream().map(r -> String.valueOf(r.get(0))).sorted().toList();
    }

    private static String answer(String query) {
        return Lean.run(MODEL, "|" + query, "m::RT", connection).rows().toString();
    }
}
