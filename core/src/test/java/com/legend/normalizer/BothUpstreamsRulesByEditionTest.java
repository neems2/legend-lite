// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import com.legend.json.Json;
import com.legend.parser.GrammarLevel;
import com.legend.parser.PmcdParser;
import com.legend.protocol.ModelReader;
import com.legend.protocol.ProtocolEmitter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rules legend-pure and legend-engine both hold of a model, so every edition's compile check holds them: each a model
 * both compilers refuse, asked beside the same model written rightly, which both compile. legend-engine's edition is
 * asked in legend-engine's grammar. An edge's test: the two upstream editions are installed with the edge.
 */
@DisplayName("what legend-pure and legend-engine both refuse, every edition refuses")
class BothUpstreamsRulesByEditionTest {

    private static final String CLASSES = """
            Class m::P { name: String[1]; age: Integer[0..1]; f: m::F[0..1]; nm(t: String[1]) { $this.name + $t }: String[1]; none() { 'x' }: String[1]; }
            Class m::F { name: String[1]; }
            Class m::S { sname: String[1]; snames: String[*]; n: Number[1]; day: StrictDate[1]; }
            Enum m::E { a, b }
            Enum m::E9 { a, b }
            """;
    private static final String STORES = """
            ###Relational
            Database m::DB ( Table PT ( ID INTEGER PRIMARY KEY, NAME VARCHAR(20), X VARCHAR(5) )
              Table FT ( ID INTEGER PRIMARY KEY, PID INTEGER, NAME VARCHAR(20) ) Join PF ( PT.ID = FT.PID ) )
            ###Relational
            Database m::DB2 ( include m::DB )
            """;
    private static final String SETS = "m::P[a]: Relational { name: [m::DB]PT.NAME } m::P[b]: Relational { name: [m::DB]PT.NAME }";

    private static List<RuntimeException> failures(Edition edition, String model) {
        return Compiler.compileFailures(model,
                edition == Edition.ENGINE ? GrammarLevel.LEGEND_ENGINE : GrammarLevel.LEGEND_LITE, edition);
    }

    private static void compiles(String... models) {
        for (String model : models) {
            for (Edition edition : Edition.values()) {
                assertEquals(List.of(), failures(edition, model), edition + ": " + model);
            }
        }
    }

    private static void refused(String words, String... models) {
        for (String model : models) {
            for (Edition edition : Edition.values()) {
                refusedOn(edition, words, model);
            }
        }
    }

    private static void refusedOn(Edition edition, String words, String model) {
        List<RuntimeException> failures = failures(edition, model);
        assertTrue(!failures.isEmpty() && String.valueOf(failures.get(0).getMessage()).contains(words),
                edition + ": '" + words + "' expected of " + model + "\nsaid: " + failures);
    }

    private static String database(String body) {
        return "###Relational\nDatabase m::D ( " + body + " )\n";
    }

    private static String mapping(String body) {
        return CLASSES + STORES + "###Mapping\nMapping m::I ( *m::P[p]: Relational { name: [m::DB]PT.NAME } )\nMapping m::M ( "
                + body + " )\n";
    }

    private static String function(String body) {
        return CLASSES + "function m::fn(p: Any[*]): Any[*] { " + body + " }\n";
    }

    @Test
    @DisplayName("a database's includes do not come back to it")
    void includesAreAcyclic() {
        compiles(STORES);
        refused("Circular include in m::D: m::D -> m::D", database("include m::D"));
        refused("Circular include in m::A: m::A -> m::B -> m::C -> m::A",
                "###Relational\nDatabase m::A ( include m::B )\n###Relational\nDatabase m::B ( include m::C )\n"
                        + "###Relational\nDatabase m::C ( include m::A )\n");
    }

    @Test
    @DisplayName("a view's name is no table's, and a join's {target} has the columns it names")
    void relationsOfADatabase() {
        String table = "Table T ( ID INTEGER PRIMARY KEY, PID INTEGER ) ";
        compiles(database(table + "View V ( a: T.ID )"), database(table + "Join J ( T.PID = {target}.ID )"));
        refused("More than one View found with the name 'T'",
                database(table + "Table U ( ID INTEGER PRIMARY KEY ) View T ( a: U.ID )"));
        refused("The column 'ZZ' can't be found in the table 'T'", database(table + "Join J ( T.PID = {target}.ZZ )"),
                database(table + "Join J ( T.PID = concat({target}.ZZ, '') )"));
    }

    @Test
    @DisplayName("a relation read by its name is one relation of the database and its includes")
    void aRelationFoundTwice() {
        String twice = "###Relational\nDatabase m::A ( Table T ( ID INTEGER ) )\n"
                + "###Relational\nDatabase m::B ( Table T ( ID INTEGER ) )\n";
        compiles(twice + database("include m::A include m::B"), twice + database("include m::A Filter X ( T.ID = 1 )"));
        refused("The relation 'T' has been found 2 times in the schema 'default' of the database 'm::D'",
                twice + database("include m::A include m::B Filter X ( T.ID = 1 )"),
                twice + database("include m::A include m::B Join J ( T.ID = {target}.ID )"),
                twice + database("include m::A Table T ( ID INTEGER ) Filter X ( T.ID = 1 )"));
        refused("The relation 'T' has been found 2 times in the schema 'S' of the database 'm::D'",
                database("Schema S ( Table T ( ID INTEGER ) ) Schema S ( Table T ( ID INTEGER ) ) Join J ( S.T.ID = {target}.ID )"));
        String view = twice + database("include m::A include m::B View V ( a: T.ID )");
        assertEquals(List.of(), failures(Edition.PURE, view), "legend-pure asks a view's read nothing");
        refusedOn(Edition.ENGINE, "The relation 'T' has been found 2 times", view);
        refusedOn(Edition.LITE, "The relation 'T' has been found 2 times", view);
    }

    @Test
    @DisplayName("a comma stands between a database's columns and nowhere else, and milestoning before them")
    void commasAndMilestoning() {
        String table = "Table T ( ID INTEGER, F DATE, E DATE ) ";
        String business = "business(BUS_FROM = F, BUS_THRU = E)";
        String processing = "processing(PROCESSING_IN = F, PROCESSING_OUT = E)";
        compiles(database("Table T ( milestoning( " + processing + ", " + business + " ) F DATE, E DATE )"),
                database(table + "View V ( a: T.ID, b: T.F )"));
        refused("Unexpected token ')'", database("Table T ( ID INTEGER, )"), database(table + "View V ( a: T.ID, )"),
                database("Table T ( milestoning( " + business + ", ) F DATE, E DATE )"),
                database("Table T ( milestoning( business(BUS_FROM = F, BUS_THRU = E,) ) F DATE, E DATE )"));
        refused("Valid alternatives: [',', ')']", database("Table T ( ID INTEGER F DATE )"),
                database(table + "View V ( a: T.ID b: T.F )"),
                database("Table T ( milestoning( " + processing + " " + business + " ) F DATE, E DATE )"),
                database("Table T ( milestoning( business(BUS_FROM = F BUS_THRU = E) ) F DATE, E DATE )"),
                database("Table T ( F DATE, E DATE milestoning( " + business + " ) )"));
        refused("expected identifier", database("Table T ( F DATE, E DATE, milestoning( " + business + " ) )"),
                database("Table T ( milestoning( " + business + " ) milestoning( " + business + " ) F DATE, E DATE )"));
    }

    @Test
    @DisplayName("a milestoning block's key is read or refused, never dropped as legend-pure's parser drops it")
    void milestoningKeys() {
        for (String dates : List.of("business(BUS_FROM = F, BUS_THRU = E%s THRU_IS_INCLUSIVE = true)",
                "business(BUS_FROM = F, BUS_THRU = E%s INFINITY_DATE = %%9999-12-31)",
                "business(BUS_FROM = F, BUS_THRU = E, THRU_IS_INCLUSIVE = true%s INFINITY_DATE = %%9999-12-31)",
                "processing(PROCESSING_IN = F, PROCESSING_OUT = E%s OUT_IS_INCLUSIVE = true)",
                "processing(PROCESSING_IN = F, PROCESSING_OUT = E%s INFINITY_DATE = %%9999-12-31)")) {
            String table = "Table T ( milestoning( " + dates + " ) F DATE, E DATE )";
            compiles(database(table.formatted(",")));
            refused("Valid alternatives: [',', ')']", database(table.formatted("")));
        }
        for (String dates : List.of("business(BUS_SNAPSHOT_DATE = F, )", "processing(PROCESSING_SNAPSHOT_DATE = F, )",
                "business(BUS_FROM = F, BUS_THRU = E, INFINITY_DATE = %9999-12-31, )")) {
            refused("Unexpected token ')'", database("Table T ( milestoning( " + dates + " ) F DATE, E DATE )"));
        }
    }

    @Test
    @DisplayName("an enumeration mapping's enumerations and their values are declared, whichever side names them")
    void enumerationMappings() {
        compiles(mapping("m::E: EnumerationMapping X { a: 'A', b: ['B', 'C'] }"),
                mapping("m::E: EnumerationMapping X { a: m::E9.a, b: [m::E9.a, m::E9.b] }"),
                mapping("meta::pure::functions::date::DayOfWeek: EnumerationMapping X { Monday: 'M' }"));
        refused("Can't find enum value 'z' in enumeration 'm::E'", mapping("m::E: EnumerationMapping X { z: 'A' }"));
        refused("Can't find enum value 'z' in enumeration 'm::E9'", mapping("m::E: EnumerationMapping X { a: m::E9.z }"),
                mapping("m::E: EnumerationMapping X { a: [m::E9.a, m::E9.z] }"));
        refused("Can't find enumeration 'm::Nope'", mapping("m::E: EnumerationMapping X { a: m::Nope.z }"));
        refused("Can't find enum value 'Mondey' in enumeration 'meta::pure::functions::date::DayOfWeek'",
                mapping("meta::pure::functions::date::DayOfWeek: EnumerationMapping X { Mondey: 'M' }"));
    }

    @Test
    @DisplayName("a store a mapping's include replaces, and the one it takes, is a store")
    void storesOfAnInclude() {
        compiles(mapping("include m::I[m::DB -> m::DB2]"));
        refused("The store 'm::P' can't be found.", mapping("include m::I[m::P -> m::DB2]"),
                mapping("include m::I[m::DB -> m::P]"));
        refused("The store 'm::E' can't be found.", mapping("include m::I[m::E -> m::DB2]"));
        refused("The store 'm::I' can't be found.", mapping("include m::I[m::DB -> m::I]"));
    }

    private static String local(String type, String value) {
        return mapping("*m::P[p]: Pure { ~src m::S name: $src.sname, +loc: " + type + ": " + value + " }");
    }

    @Test
    @DisplayName("a mapping's own property is of a type the model has, and its value is of that type")
    void localProperties() {
        compiles(local("String[1]", "$src.sname"), local("Number[*]", "$src.n"),
                mapping("*m::P[p]: Relational { +loc: String[1]: [m::DB]PT.X, name: [m::DB]PT.NAME }"));
        refused("Can't find type 'm::Nope'", local("m::Nope[1]", "$src.sname"),
                mapping("*m::P[p]: Relational { +loc: m::Nope[1]: [m::DB]PT.X, name: [m::DB]PT.NAME }"),
                mapping("*m::P[p]: Relational { name: [m::DB]PT.NAME, f ( name: [m::DB]PT.X, +loc: m::Nope[1]: [m::DB]PT.X ) }"));
        refused("'String' is not in the class hierarchy of 'Integer'", local("Integer[1]", "$src.sname"));
        refused("'Float' is not in the class hierarchy of 'Integer'", local("Integer[1]", "1.5"));
        refused("'String' is not in the class hierarchy of 'm::E'", local("m::E[1]", "$src.sname"));
        refused("'StrictDate' is not in the class hierarchy of 'DateTime'", local("DateTime[1]", "$src.day"));
        refused("Multiplicity error: [1] doesn't subsume [*]", local("String[1]", "$src.snames"));
    }

    /** A mapping whose set of {@code m::P} declares {@code +loc: m::F[1]} of {@code value}, over a source with an object
     *  of another class ({@code k}), many of it, and one of {@code m::F} itself. */
    private static String handedOn(String value, String rest) {
        return "Class m::K { f: String[1]; }\nClass m::T { f: String[1]; k: m::K[1]; ks: m::K[*]; same: m::F[1]; }\n"
                + mapping(rest + " *m::P[p]: Pure { ~src m::T name: $src.f, +loc: m::F[1]: " + value + " }");
    }

    @Test
    @DisplayName("a mapping's own property hands its value on as a declared one does: of the source class its set reads")
    void localPropertiesHandedOn() {
        String set = "*m::F: Pure { ~src m::K name: $src.f }";
        String union = "*m::F: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }"
                + " m::F[a]: Pure { ~src m::K name: $src.f } m::F[b]: Pure { ~src m::K name: $src.f }";
        compiles(handedOn("$src.k", set), handedOn("$src.k", union),
                handedOn("$src.k", "include m::J") + "Mapping m::J ( " + set + " )\n");
        for (Edition edition : List.of(Edition.ENGINE, Edition.LITE)) {
            // legend-pure alone refuses an object of the property's own class that no set takes
            assertEquals(List.of(), failures(edition, handedOn("$src.same", "")), edition.name());
            refusedOn(edition, "'String' is not in the class hierarchy of 'm::K'", handedOn("$src.f", set));
            refusedOn(edition, "'String' is not in the class hierarchy of 'm::K'", handedOn("$src.f", union));
        }
        refusedOn(Edition.PURE, "'m::K' is not 'String'", handedOn("$src.f", set));
        assertEquals(List.of(), failures(Edition.PURE, handedOn("$src.f", union)), "legend-pure asks a union's value nothing");
        refused("Multiplicity error: [1] doesn't subsume [*]", handedOn("$src.ks", set));
    }

    @Test
    @DisplayName("a mapping's own property of an enumeration, read through an enumeration mapping, takes its source values")
    void localPropertiesTransformed() {
        // as legend-engine writes it in JSON; lite's text reader does not read a transformer on such a line
        String line = "+loc: m::E[1]: $src.";
        for (Edition edition : Edition.values()) {
            assertEquals(List.of(), transformed(edition, line + "sname"), edition.name());
        }
        for (Edition edition : List.of(Edition.ENGINE, Edition.LITE)) {
            assertTrue(String.valueOf(transformed(edition, line + "day")).contains(
                    "'StrictDate' is not in the class hierarchy of 'String'"), edition.name());
        }
        assertEquals(List.of(), transformed(Edition.PURE, line + "day"), "legend-pure asks a transformer's value nothing");
    }

    private static List<RuntimeException> transformed(Edition edition, String line) {
        String json = ProtocolEmitter.emit(PmcdParser.parseModel(mapping("m::E: EnumerationMapping X { a: 'A', b: 'B' }"
                + " *m::P[p]: Pure { ~src m::S name: $src.sname, " + line + " }")));
        String named = json.replace("\"explodeProperty\":false,\"localMappingProperty\"",
                "\"enumMappingId\":\"X\",\"explodeProperty\":false,\"localMappingProperty\"");
        assertTrue(!named.equals(json), "the local property's line names X");
        return Compiler.compileFailures(ModelReader.read(Json.parse(named, new Json.Config(4096))), edition);
    }

    private static String lines(String body) {
        return mapping("*m::P[p]: Relational { " + body + " } m::F[f]: Relational { name: [m::DB]FT.NAME }");
    }

    @Test
    @DisplayName("a relational line names the database of each table and join it reads, whatever its main table names")
    void aLineNamesItsDatabase() {
        String main = "~mainTable [m::DB]PT ";
        String association = "Association m::Owning { owner: m::P[0..1]; parts: m::F[*]; }\n";
        compiles(lines(main + "name: [m::DB]PT.NAME, f: [m::DB]@PF"), lines("name: concat([m::DB]PT.NAME, [m::DB]PT.X)"),
                lines(main + "name: [m::DB]@PF | FT.NAME"), lines(main + "scope([m::DB]PT) ( name: NAME )"),
                lines(main + "scope([m::DB]) ( name: PT.NAME, f: @PF )"),
                lines("~primaryKey ( [m::DB]PT.NAME ) " + main + "name: [m::DB]PT.NAME"),
                association + lines(main + "name: [m::DB]PT.NAME } m::Owning: Relational { AssociationMapping"
                        + " ( parts[p, f]: [m::DB]@PF, owner[f, p]: [m::DB]@PF )"));
        refused("a column reference requires a database — [DB] before PT.NAME", lines("name: PT.NAME"),
                lines(main + "name: PT.NAME"), lines(main + "name: concat(PT.NAME, 'a')"),
                lines("~groupBy ( PT.NAME ) " + main + "name: [m::DB]PT.NAME"),
                lines("~primaryKey ( PT.NAME ) " + main + "name: [m::DB]PT.NAME"));
        refused("a column reference requires a database — [DB] before PT.X",
                lines(main + "name: concat([m::DB]PT.NAME, PT.X)"), lines(main + "name: [m::DB]PT.NAME, f ( name: PT.X )"));
        refused("a join navigation requires a database — [DB] before @PF", lines(main + "name: [m::DB]PT.NAME, f: @PF"),
                lines(main + "name: @PF | FT.NAME"),
                association + lines(main + "name: [m::DB]PT.NAME } m::Owning: Relational { AssociationMapping"
                        + " ( parts[p, f]: @PF, owner[f, p]: @PF )"));
    }

    @Test
    @DisplayName("an operation set's function: legend-pure compiles one of the model's own, legend-engine none but the router's")
    void operationSets() {
        String own = "function m::op(o: meta::pure::mapping::OperationSetImplementation[1]): meta::pure::mapping::SetImplementation[*] { [] }\n";
        String call = "_OperationSetImplementation_1__SetImplementation_MANY_";
        String router = "meta::pure::router::operations::";
        compiles(mapping("*m::P: Operation { " + router + "union" + call + "(a, b) } " + SETS),
                mapping("*m::P: Operation { " + router + "merge" + call + "(a, b) } " + SETS));
        for (String function : List.of("m::op" + call + "(a, b)", "m::op" + call + "([a, b], {x: m::P[1], y: m::P[1] | true})",
                "union" + call + "(a, b)")) {
            String model = own + mapping("*m::P: Operation { " + function + " } " + SETS);
            refusedOn(Edition.ENGINE, "Unknown operation of class mapping 'm_P' in mapping 'm::M'", model);
            refusedOn(Edition.LITE, "Unknown operation of class mapping 'm_P' in mapping 'm::M'", model);
        }
        assertEquals(List.of(), failures(Edition.PURE, own + mapping("*m::P: Operation { m::op" + call + "(a, b) } " + SETS)));
    }

    @Test
    @DisplayName("a type is given the variables it declares, wherever the text writes it")
    void typeVariables() {
        String varchar = "meta::pure::precisePrimitives::Varchar";
        String numeric = "meta::pure::precisePrimitives::Numeric";
        compiles(CLASSES + "Class m::K { a: " + varchar + "(10)[1]; }", function("$p->cast(@" + varchar + "(10))"),
                function("$p->cast(@" + numeric + "(10, 2))"), function("let g = {x: " + varchar + "(10)[1] | $x}; $g;"));
        refused("Wrong type variables count (1) for type: P", CLASSES + "Class m::K { a: m::P(1)[1]; }",
                CLASSES + "function m::g(a: m::P(1)[1]): Any[*] { 1 }", CLASSES + "function m::g(): m::P(1)[*] { [] }",
                CLASSES + "Association m::A { a: m::P(1)[1]; b: m::F[1]; }");
        refused("Wrong type variables count (0) for type: Varchar(x:Integer)", function("$p->cast(@" + varchar + ")"),
                function("let g = {x: " + varchar + "[1] | $x}; $g;"), function("$p->cast(@List<" + varchar + ">)"),
                function("$p->cast(@meta::pure::metamodel::relation::Relation<(a:" + varchar + ")>)"),
                function("$p->match([x: " + varchar + "[*] | 1])"));
        refused("Wrong type variables count (1) for type: Numeric(precision:Integer,scale:Integer)",
                function("$p->cast(@" + numeric + "(10))"));
        refused("Wrong type variables count (1) for type: Integer", function("$p->cast(@Integer(1))"));
        refused("Error for type: Varchar(x:Integer), 'a' is not an instance of Integer",
                function("$p->cast(@" + varchar + "('a'))"));
    }

    @Test
    @DisplayName("a package holds one thing of a name; a function's is its signature")
    void packagesAndElements() {
        compiles("Class m::A { a: String[1]; }\nClass n::A::B { b: String[1]; }",
                "function m::A(): Any[*] { 1 }\nClass m::A::B { b: String[1]; }");
        refused("The element 'A' already exists in the package 'm'",
                "Class m::A { a: String[1]; }\nClass m::A::B { b: String[1]; }",
                "Class m::A::B { b: String[1]; }\nClass m::A { a: String[1]; }",
                "Enum m::A { a }\nClass m::A::b::C { b: String[1]; }",
                "Profile m::A { stereotypes: [x]; }\nfunction m::A::f(): Any[*] { 1 }",
                "###Relational\nDatabase m::A ( )\n###Pure\nClass m::A::B { b: String[1]; }");
    }

    @Test
    @DisplayName("a call two of the model's functions take alike is ambiguous")
    void functionsAlike() {
        String two = "Class m1::X { }\nfunction m1::g(i: Integer[1]): Integer[1] { $i }\nfunction m2::g(i: Integer[1]): Integer[1] { $i }\n";
        compiles(two + "function m::f(): Any[*] { m1::g(1) + m2::g(2) }");
        refused("ambiguous overload of 'm1::g'", "import m1::*;\nimport m2::*;\n" + two + "function m::f(): Any[*] { g(1) }");
    }

    @Test
    @DisplayName("a path navigates, and a tree calls a derived property with the arguments it takes")
    void pathsAndTrees() {
        compiles(function("#/m::P/name#"), function("#{ m::P { name, none(), nm('a') } }#"));
        refused("A path must contain at least one navigation", function("#/m::P#"));
        refused("class m::P has no property 'nm' of 0 argument(s)", function("#{ m::P { nm } }#"), function("#{ m::P { nm() } }#"));
        refused("class m::P has no property 'nm' of 2 argument(s)", function("#{ m::P { nm('a', 'b') } }#"));
        refused("class m::P has no property 'none' of 1 argument(s)", function("#{ m::P { none('a') } }#"));
    }
}
