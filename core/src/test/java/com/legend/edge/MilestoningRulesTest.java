// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.edge;

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * legend-pure's rules of a milestoned class, on its edition and lite's: a class hierarchy's temporal stereotypes, the
 * dates of {@code all()}, and the dates a milestoned property is read with, over every way of writing the read. Every
 * answer expected of legend-pure's edition is legend-pure 5.99.0's to the same model. Lite's edition differs in one
 * thing (register milestoning-context-by-edition): a read with no date is refused where none can reach it, not where
 * legend-pure's compiler cannot follow one. legend-engine compiles them all, but for a milestoned association end its
 * own rule refuses.
 */
@DisplayName("a milestoned class's stereotypes, extents and reads, as legend-pure answers each")
class MilestoningRulesTest {

    /** A class's strategy by a letter: none, business, processing, bitemporal. */
    private static final Map<Character, String> STEREOTYPE = Map.of('n', "", 'b', "<<temporal.businesstemporal>> ",
            'p', "<<temporal.processingtemporal>> ", 't', "<<temporal.bitemporal>> ");
    private static final Map<Character, String> DATES = Map.of('n', "", 'b', "%2015", 'p', "%2015", 't', "%2015, %2016");

    /** The columns of a table of reads: the strategies of the class read and of the property's class. */
    private static final List<String> PAIRS = List.of("nb", "np", "nt", "bb", "bp", "bt", "pb", "pp", "pt", "tb", "tp", "tt");

    /** Where no form of the property takes the dates given ("dates"), where none reaches a read written without
     *  ("context"), where a path's or a tree's step is written without them ("path", "tree"), where the property has
     *  no such form at all ("form"). */
    private static String answer(Edition edition, String model) {
        List<RuntimeException> failures = Compiler.compileFailures(model, edition);
        if (failures.isEmpty()) {
            return "ok";
        }
        if (!(failures.get(0) instanceof LegendCompileException e) || e.record() == null
                || !(e.record().code() instanceof CompileKind kind)) {
            return "form";
        }
        return switch (kind) {
            case MILESTONED_PROPERTY_DATES -> "dates";
            case MILESTONED_PROPERTY_NO_CONTEXT -> "context";
            case PATH_PROPERTY_ARGUMENTS -> "path";
            case MILESTONED_TREE_DATES -> "tree";
            case TREE_PROPERTY_ARGUMENTS -> "form";
            default -> kind.name();
        };
    }

    private static String said(Edition edition, String model) {
        return String.join("\n", Compiler.compileFailures(model, edition).stream().map(RuntimeException::getMessage).toList());
    }

    private static String classes(String pair) {
        String owner = STEREOTYPE.get(pair.charAt(0));
        return "Class " + owner + "m::O { id: Integer[1]; tgt: m::T[0..1]; self: m::O[*]; }\n"
                + "Class " + owner + "m::OS extends m::O { }\n"
                + "Class " + STEREOTYPE.get(pair.charAt(1)) + "m::T { name: String[1]; }\n"
                + "Class m::R { os: m::O[*]; }\n";
    }

    private static String function(String body) {
        return "function m::f(p: m::O[1], ps: m::O[*]): Any[*]\n{\n  " + body + "\n}\n";
    }

    private static String over(String pair, String form) {
        return form.replace("ALL", "m::O.all(" + DATES.get(pair.charAt(0)) + ")")
                .replace("DATES", DATES.get(pair.charAt(0)));
    }

    /** {@code form} over each pair of strategies, in the order of {@link #PAIRS}. */
    private static String row(Edition edition, String form) {
        List<String> answers = new ArrayList<>();
        for (String pair : PAIRS) {
            answers.add(answer(edition, classes(pair) + function(over(pair, form))));
        }
        return String.join(" ", answers);
    }

    private static void table(String... rows) {
        for (int i = 0; i < rows.length; i += 2) {
            assertEquals(rows[i + 1].replaceAll(" +", " "), row(Edition.PURE, rows[i]), rows[i]);
        }
    }

    @Test
    @DisplayName("the forms a milestoned property has, by its class's strategy and its owner's")
    void formsOfAProperty() {
        table("ALL.tgt.name", "dates dates dates ok dates dates dates ok dates ok ok ok",
                "ALL.tgt(%2016).name", "ok ok dates ok ok ok ok ok ok ok ok ok",
                "ALL.tgt(%latest).name", "ok ok dates ok ok ok ok ok ok ok ok ok",
                "ALL.tgt(%2016, %2017).name", "form form ok form form ok form form ok form form ok",
                "ALL.tgtAllVersions.name", "ok ok ok ok ok ok ok ok ok ok ok ok",
                "ALL.tgtAllVersionsInRange(%2015, %2016).name", "ok ok form ok ok form ok ok form ok ok form");
    }

    /** Each way of writing a read with no date that a date reaches. */
    private static final List<String> REACHED = List.of("ALL->map(o|$o.tgt.name)", "ALL->filter(o|$o.tgt.name == 'x')",
            "ALL->exists(o|$o.tgt.name == 'x')", "ALL->map({o: m::O[1]|$o.tgt.name})", "ALL->map(o|$o.tgt->isEmpty())",
            "ALL->project([o|$o.tgt.name], ['a'])", "ALL->project([o|$o.id, o|$o.tgt.name], ['i', 'a'])",
            "ALL->filter(o|$o.id == 1).tgt.name", "ALL->filter(o|$o.id == 1)->filter(q|$q.tgt.name == 'x')",
            "ALL->subType(@m::OS).tgt.name", "ALL->whenSubType(@m::OS).tgt.name", "ALL->subType(@m::OS)->map(o|$o.tgt.name)",
            "ALL.self.tgt.name", "ALL.self->map(o|$o.tgt.name)", "ALL->filter(o|$o.id->exists(i|$o.tgt.name == 'x'))");

    /** Each way of writing one whose date legend-pure's compiler does not follow; lite's resolver answers each of them
     *  its reader runs at the date the extent was read at. */
    private static final List<String> NOT_FOLLOWED = List.of("$p.tgt.name", "$ps->map(o|$o.tgt.name)",
            "ALL->toOne().tgt.name", "ALL->first().tgt.name", "ALL->at(0).tgt.name", "ALL->take(1).tgt.name",
            "ALL->cast(@m::OS).tgt.name", "ALL->sortBy(o|$o.id).tgt.name", "ALL->sortBy(o|$o.tgt.name->toOne())",
            "ALL->map(o|$o).tgt.name", "ALL->map(o|$o)->map(q|$q.tgt.name)", "ALL->concatenate(ALL).tgt.name",
            "ALL->removeDuplicates().tgt.name", "ALL->forAll(o|$o.tgt.name == 'x')", "if(true, |ALL, |ALL).tgt.name",
            "let o = ALL; $o.tgt.name;", "let o = ALL->toOne(); $o.tgt.name;", "let o = ALL; $o->map(x|$x.tgt.name);",
            "let g = {o: m::O[1]|$o.tgt.name}; ALL->map($g);", "{o: m::O[1]|$o.tgt.name}->eval(ALL->toOne())",
            "ALL->match([o: m::O[*]|$o.tgt.name])",
            "ALL->project(~[a: o|$o.tgt.name])", "ALL->project([col({o: m::O[1]|$o.tgt.name}, 'a')])",
            "ALL->groupBy([o|$o.tgt.name], [agg({x: m::O[1]|$x.id}, y|$y->count())], ['a', 'b'])",
            "ALL->groupBy([o|$o.id], [agg({x: m::O[1]|$x.tgt.name}, y|$y->count())], ['a', 'b'])");

    /** Each way of writing one no date can reach: a read of every version. */
    private static final List<String> OF_EVERY_VERSION = List.of("m::O.allVersions().tgt.name",
            "m::O.allVersions()->map(o|$o.tgt.name)", "m::O.allVersions()->filter(o|$o.id == 1).tgt.name",
            "m::O->getAllVersionsInRange(%2015, %2016)->filter(o|$o.tgt.name == 'x')", "ALL.selfAllVersions.tgt.name",
            "ALL.selfAllVersions->map(o|$o.tgt.name)", "ALL->map(o|$o.selfAllVersions->exists(q|$q.tgt.name == 'x'))",
            "ALL->map(#/m::O/selfAllVersions/tgt/name#)");

    private static final String REACHES = "dates dates dates ok dates dates dates ok dates ok ok ok";
    private static final String DOES_NOT = "dates dates dates context dates dates dates context dates context context context";

    @Test
    @DisplayName("a read with no date is one a date reaches")
    void aDateReachesARead() {
        for (String form : REACHED) {
            assertEquals(REACHES, row(Edition.PURE, form), "PURE " + form);
            assertEquals(REACHES, row(Edition.LITE, form), "LITE " + form);
        }
        for (String form : NOT_FOLLOWED) {
            assertEquals(DOES_NOT, row(Edition.PURE, form), "PURE " + form);
            assertEquals(REACHES, row(Edition.LITE, form), "LITE " + form);
        }
        // legend-engine's compiler refuses none of them
        for (String form : Stream.concat(REACHED.stream(), NOT_FOLLOWED.stream()).toList()) {
            assertEquals("ok ok ok ok ok ok ok ok ok ok ok ok", row(Edition.ENGINE, form), "ENGINE " + form);
        }
    }

    @Test
    @DisplayName("every version has no one date: a read of it with none is refused on both editions")
    void ofEveryVersion() {
        for (String form : OF_EVERY_VERSION) {
            for (Edition edition : List.of(Edition.PURE, Edition.LITE)) {
                for (String pair : List.of("bb", "pp", "tb", "tp", "tt")) {
                    if (pair.charAt(0) == 't' && form.contains("InRange") || edition == Edition.PURE && form.contains("#/")
                            && pair.charAt(1) != 'b') {
                        continue;
                    }
                    assertEquals("context", answer(edition, classes(pair) + function(over(pair, form))),
                            edition + " " + pair + " " + form);
                }
            }
        }
        for (Edition edition : List.of(Edition.PURE, Edition.LITE)) {
            assertEquals("ok", answer(edition, classes("bb") + function("m::O.allVersions().tgt(%2015).name")));
        }
    }

    @Test
    @DisplayName("a read from a dated read, a sweep of versions, a class with none")
    void fromAnotherRead() {
        table("m::R.all().os(DATES).tgt.name", "dates dates dates ok dates dates dates ok dates ok ok ok",
                "m::R.all().os(DATES)->map(o|$o.tgt.name)", "dates dates dates ok dates dates dates ok dates ok ok ok",
                "m::R.all().os(DATES)->toOne().tgt.name",
                "dates dates dates context dates dates dates context dates context context context",
                "m::R.all().os.tgt.name", "dates dates dates dates dates dates dates dates dates dates dates dates",
                "ALL.selfAllVersions.tgt.name",
                "form form form context dates dates dates context dates context context context",
                "$p.tgt(%2015).name", "ok ok dates ok ok context ok ok context ok ok context");
    }

    @Test
    @DisplayName("a derived property's $this carries no date")
    void aDerivedProperty() {
        String[] reads = {"$this.tgt.name", "dates dates dates context dates dates dates context dates context context context",
                "$this.tgt(%2015).name", "ok ok dates ok ok context ok ok context ok ok context",
                "$this.tgtAllVersions.name", "ok ok ok ok ok ok ok ok ok ok ok ok"};
        for (int i = 0; i < reads.length; i += 2) {
            List<String> answers = new ArrayList<>();
            for (String pair : PAIRS) {
                answers.add(answer(Edition.PURE, classes(pair).replace("self: m::O[*]; }",
                        "self: m::O[*]; q() { " + "READ" + " }: String[*]; }").replace("READ", reads[i])));
            }
            assertEquals(reads[i + 1], String.join(" ", answers), reads[i]);
        }
    }

    @Test
    @DisplayName("on legend-pure's edition a path takes a business date alone from its context, a tree none")
    void pathsAndTrees() {
        table("let q = #/m::O/tgt/name#;", "context path path context path path context path path context path path",
                "let q = #/m::O/tgt(%2015)/name#;", "ok ok path ok ok path ok ok path ok ok path",
                "let q = #/m::O/tgt(%2015, %2016)/name#;", "form form ok form form ok form form ok form form ok",
                "let q = #/m::O/tgtAllVersions/name#;", "ok ok ok ok ok ok ok ok ok ok ok ok",
                "ALL->map(#/m::O/tgt/name#)", "context path path ok path path ok path path ok path path",
                "ALL->project([#/m::O/tgt/name#], ['a'])", "context path path ok path path ok path path ok path path",
                "ALL->project([#/m::O/id#, #/m::O/tgt/name#], ['i', 'a'])",
                "context path path ok path path ok path path ok path path",
                "ALL->map(#/m::O/self/tgt/name#)", "context path path ok path path path path path path path path",
                "let t = #{m::O { tgt { name } }}#;", "tree tree tree tree tree tree tree tree tree tree tree tree",
                "let t = #{m::O { tgt(%2015) { name } }}#;", "ok ok tree ok ok tree ok ok tree ok ok tree",
                "let t = #{m::O { tgt(%latest) { name } }}#;", "ok ok tree ok ok tree ok ok tree ok ok tree",
                "let t = #{m::O { tgt(%2015, %2016) { name } }}#;", "tree tree ok tree tree ok tree tree ok tree tree ok",
                "let t = #{m::O { tgtAllVersions { name } }}#;", "ok ok ok ok ok ok ok ok ok ok ok ok",
                "let t = #{m::O { self(%2015) { tgt(%2016) { name } } }}#;",
                "form form form ok ok tree ok ok tree tree tree tree");
        // on lite's, each is held as any read is
        for (String form : List.of("let q = #/m::O/tgt/name#;", "ALL->map(#/m::O/tgt/name#)", "ALL->map(#/m::O/self/tgt/name#)",
                "ALL->project([#/m::O/tgt/name#], ['a'])", "let t = #{m::O { tgt { name } }}#;",
                "let t = #{m::O { self { tgt { name } } }}#;")) {
            assertEquals(REACHES, row(Edition.LITE, form), "LITE " + form);
        }
        assertEquals("ok ok dates ok ok ok ok ok ok ok ok ok", row(Edition.LITE, "let t = #{m::O { tgt(%2015) { name } }}#;"));
        assertEquals("form form form context dates dates dates context dates context context context",
                row(Edition.LITE, "let t = #{m::O { selfAllVersions { tgt { name } } }}#;"));
    }

    /** {@code extent} of a class of no strategy, then of each. */
    private static String extents(Edition edition, String extent) {
        List<String> answers = new ArrayList<>();
        for (char s : "nbpt".toCharArray()) {
            answers.add(answer(edition, "Class " + STEREOTYPE.get(s) + "m::A { id: Integer[1]; }\n"
                    + "function m::f(d: Date[1]): Any[*] { " + extent + " }"));
        }
        return String.join(" ", answers);
    }

    @Test
    @DisplayName("all() takes its class's dates, allVersions() and a range a class that has them")
    void extents() {
        String[] rows = {
                "m::A.all()", "ok TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES",
                "m::A.all(%2015)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "m::A.all($d)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "m::A.all(%latest)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "m::A.all(%2015, %latest)", "NOT_TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES ok",
                "m::A->getAll(%2015)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "m::A.allVersions()", "ALL_VERSIONS_NOT_TEMPORAL ok ok ok",
                "m::A->getAllVersionsInRange(%2015, %2016)", "ALL_VERSIONS_IN_RANGE_TYPE ok ok ALL_VERSIONS_IN_RANGE_TYPE",
                // the date a lambda's let holds, however it is worked out
                "[1, 2]->map(x|let e = today(); m::A.all($e);)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "{|let e = $d->adjust(1, DurationUnit.DAYS); m::A->getAll($e);}->eval()",
                "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "if(true, |let e = $d; m::A.all($e)->size();, |0)", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                // the class a let holds
                "let c = m::A; $c->getAll();", "ok TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES",
                "let b = m::A; let c = $b; $c->getAll(%2015);", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "{|let c = m::A; let e = today(); $c->getAll($e);}->eval()", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES",
                "let c = m::A; [1]->map(x|$c->getAll(%2015)->size());", "NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES"};
        for (int i = 0; i < rows.length; i += 2) {
            for (Edition edition : List.of(Edition.PURE, Edition.LITE)) {
                assertEquals(rows[i + 1], extents(edition, rows[i]), edition + " " + rows[i]);
            }
        }
        // a date given as a call is one, but to legend-pure's compiler
        for (String given : List.of("m::A->getAll(today())", "m::A->getAll($d->adjust(1, DurationUnit.DAYS))")) {
            assertEquals("NOT_TEMPORAL_ALL_DATES ok ok TEMPORAL_ALL_DATES", extents(Edition.LITE, given), given);
            assertEquals("ok TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES TEMPORAL_ALL_DATES", extents(Edition.PURE, given), given);
        }
        String bitemporal = "Class <<temporal.bitemporal>> m::A { id: Integer[1]; }\nfunction m::f(): Any[*] { m::A.all(%2015) }";
        assertEquals("The type A is  [bitemporal], [processingDate,businessDate] should be supplied as a parameter to all()",
                said(Edition.PURE, bitemporal));
        assertEquals("", said(Edition.ENGINE, bitemporal));
    }

    @Test
    @DisplayName("%latest is a date of an extent or a milestoned read, and nothing else")
    void latest() {
        String model = classes("bb") + "function m::h(d: Date[1]): Date[1] { $d }\n";
        for (String body : List.of("ALL->filter(o|$o.businessDate == %latest)", "let q = %latest;", "[%latest, %2015]", "%latest",
                "{|%latest}", "if(true, |%latest, |%2015)", "m::h(%latest)")) {
            assertEquals("%latest may only be used as an argument to milestoned properties",
                    said(Edition.PURE, model + function(over("bb", body))), body);
        }
    }

    /** The classes that hold a hierarchy's rule: the same stereotype, or none, at every level. */
    @Test
    @DisplayName("a hierarchy's classes write one temporal stereotype, every one of them")
    void hierarchies() {
        for (char a : "nbpt".toCharArray()) {
            for (char b : "nbpt".toCharArray()) {
                for (char c : "nbpt".toCharArray()) {
                    String chain = "Class " + STEREOTYPE.get(a) + "m::A { }\nClass " + STEREOTYPE.get(b)
                            + "m::B extends m::A { }\nClass " + STEREOTYPE.get(c) + "m::C extends m::B { }\n";
                    String parents = "Class " + STEREOTYPE.get(a) + "m::A { }\nClass " + STEREOTYPE.get(b)
                            + "m::B { }\nClass " + STEREOTYPE.get(c) + "m::C extends m::A, m::B { }\n";
                    // two parents: the stereotype of either is both's, for the class under them
                    boolean one = a == b ? a == c : a == 'n' ? b == c : b == 'n' && a == c;
                    for (Edition edition : List.of(Edition.PURE, Edition.LITE)) {
                        assertEquals(a == b && b == c, said(edition, chain).isEmpty(), edition + "\n" + chain);
                        assertEquals(one, said(edition, parents).isEmpty(), edition + "\n" + parents);
                    }
                    assertEquals("", said(Edition.ENGINE, chain + parents.replace("m::", "n::")));
                }
            }
        }
    }

    @Test
    @DisplayName("what is said of a hierarchy, and of a property of a generated name")
    void whatIsSaid() {
        String business = "Class <<temporal.businesstemporal>> m::A { }\n";
        String both = "Class <<temporal.businesstemporal>> m::A { }\nClass m::B { }\n";
        Map<String, String> said = Map.of(
                business + "Class m::C extends m::A { }", "Temporal stereotypes must be applied at all levels in a temporal"
                        + " class hierarchy, top most supertype m::A has milestoning stereotype: 'businesstemporal'",
                both + "Class m::C extends m::A, m::B { }", "Temporal stereotypes must be applied at all levels in a temporal"
                        + " class hierarchy, top most supertypes m::A, m::B have milestoning stereotype: 'businesstemporal'",
                business + "Class <<temporal.bitemporal>> m::C extends m::A { }", "All temporal stereotypes in a hierarchy must"
                        + " be the same, class m::C is bitemporal, top most supertype m::A has milestoning stereotype:"
                        + " 'businesstemporal'",
                "Class m::A { }\nClass <<temporal.processingtemporal>> m::C extends m::A { }", "All temporal stereotypes in a"
                        + " hierarchy must be the same, class m::C is processingtemporal, top most supertype m::A is not temporal",
                "Class m::A { }\nClass m::B { }\nClass <<temporal.processingtemporal>> m::C extends m::A, m::B { }", "All temporal"
                        + " stereotypes in a hierarchy must be the same, class m::C is processingtemporal, top most supertypes"
                        + " m::A, m::B are not temporal",
                "Class <<temporal.processingtemporal, temporal.businesstemporal>> m::A { }", "A Type may only have one Temporal"
                        + " Stereotype, 'm::A' has [businesstemporal, processingtemporal]",
                "Class <<temporal.businesstemporal>> m::A { milestoning: String[1]; businessDate: Date[1]; processingDate: Date[1]; }",
                "Type: m::A has temporal specification: [businessDate, milestoning] properties: [businessDate, milestoning] are"
                        + " reserved and should not be explicit in the Model");
        said.forEach((model, sentence) -> {
            assertEquals(sentence, said(Edition.PURE, model), model);
            assertEquals(sentence, said(Edition.LITE, model), model);
            assertEquals("", said(Edition.ENGINE, model), model);
        });
        // a class that is not temporal generates none, a derived property is not one of them
        assertEquals("", said(Edition.PURE, "Class m::A { businessDate: Date[1]; milestoning: String[1]; }"));
        assertEquals("", said(Edition.PURE, "Class <<temporal.businesstemporal>> m::A { businessDate() { %2015 }: Date[1]; }"));
        assertEquals("", said(Edition.PURE, "Class <<temporal.businesstemporal>> m::A extends Any { }"));
    }

    @Test
    @DisplayName("a property is read by the class that declares it, not the one it is read of")
    void declaredByAParentWithNoDates() {
        String model = "Class <<temporal.businesstemporal>> m::A { a: m::T[0..1]; }\nClass m::B { b: m::T[0..1]; }\n"
                + "Class <<temporal.businesstemporal>> m::C extends m::A, m::B { }\n"
                + "Class <<temporal.businesstemporal>> m::T { name: String[1]; }\n";
        assertEquals("ok", answer(Edition.PURE, model + "function m::f(): Any[*] { m::C.all(%2015).a.name }"));
        assertEquals("dates", answer(Edition.PURE, model + "function m::f(): Any[*] { m::C.all(%2015).b.name }"));
    }

    @Test
    @DisplayName("a model-to-model line's $src carries no date; its set's own extent takes none")
    void modelToModel() {
        for (String line : List.of("n: $src.tgt(%2015).name", "n: $src.tgt($src.businessDate).name",
                "n: m::T.all(%2015).name->first()", "n: $src.tgtAllVersions.name->first()")) {
            assertEquals("ok", answer(Edition.PURE, m2m(line)), line);
        }
        assertEquals("context", answer(Edition.PURE, m2m("n: $src.tgt.name")));
        assertEquals("TEMPORAL_ALL_DATES", answer(Edition.PURE, m2m("n: m::T.all().name->first()")));
        for (String line : List.of("n: m::T->getAll(today()).name->first()", "~filter m::T->getAll(today())->isEmpty() n: 'x'")) {
            assertEquals("ok", answer(Edition.LITE, m2m(line)), line);
            assertEquals("TEMPORAL_ALL_DATES", answer(Edition.PURE, m2m(line)), line);
        }
    }

    private static String m2m(String line) {
        return classes("bb") + "Class m::V { n: String[0..1]; }\n###Mapping\nMapping m::M\n(\n  *m::V[v]: Pure { ~src m::O "
                + line + " }\n)\n";
    }

    @Test
    @DisplayName("legend-engine's own rule: an association's end, without all its dates, needs another milestoned end")
    void legendEnginesRuleOfAnAssociationsEnd() {
        String[] rows = {"ALL.tgt.name", "end end end ok ok ok ok ok ok ok ok ok",
                "ALL.tgt(%2016).name", "ok ok end ok ok ok ok ok ok ok ok ok",
                "ALL->map(o|$o.tgt.name)", "end end end ok ok ok ok ok ok ok ok ok"};
        for (int i = 0; i < rows.length; i += 2) {
            List<String> answers = new ArrayList<>();
            for (String pair : PAIRS) {
                answers.add(answer(Edition.ENGINE, "Class " + STEREOTYPE.get(pair.charAt(0)) + "m::O { id: Integer[1]; }\nClass "
                        + STEREOTYPE.get(pair.charAt(1)) + "m::T { name: String[1]; }\n"
                        + "Association m::OT { tgt: m::T[0..1]; own: m::O[*]; }\n" + function(over(pair, rows[i])))
                        .replace("MILESTONED_END_NO_DATE", "end"));
            }
            assertEquals(rows[i + 1], String.join(" ", answers), rows[i]);
        }
    }

    @Test
    @DisplayName("an extent of a class given as a value fails no compile")
    void aClassGivenAsAValue() {
        String model = "Class m::A { id: Integer[1]; }\nfunction m::f(c: Class<m::A>[1]): Any[*] { $c->getAll() }";
        for (Edition edition : Edition.values()) {
            assertEquals("", said(edition, model), edition.name());
        }
    }
}
