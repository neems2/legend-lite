// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.Compiler;
import com.legend.compiler.element.PureModelContext;
import com.legend.compiler.spec.SpecCompiler;
import com.legend.error.LegendCompileException;
import com.legend.error.MappingResolutionException;
import com.legend.error.ModelException;
import com.legend.resolver.ClassSources;
import com.legend.resolver.StampedCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mapping's record (the normalizer on demand, step 1: docs/designs/2026-12-16-normalizer-on-demand.md): the
 * reference and structure checks the expansion raised from inside now run in the pre-pass (MappingReferences), a
 * strict build rejecting the first, a module build poisoning the set or the association mapping; a model error the
 * expansion used to raise for a shape lite cannot write yet is a gap, refused when a query needs it.
 */
class MappingRecordTest {

    private static final String MODEL = """
            Class w::Person { name: String[1]; age: Integer[0..1]; }
            Class w::Firm { legal: String[1]; }
            Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
            ###Relational
            Database w::DB (
              Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), AGE INTEGER, FIRM_ID INTEGER)
              Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
              Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
            )
            ###Mapping
            Mapping w::M (
              *w::Person : Relational { ~mainTable [w::DB] PERSON name: %s, age: [w::DB] PERSON.AGE }
              *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
              w::Emp : Relational { AssociationMapping ( firm: [w::DB]@%s, staff: [w::DB]@PersonFirm ) }
            )
            """;

    private static String model(String name, String join) {
        return MODEL.formatted(name, join);
    }

    private static Compiler.BuiltModule module(String text) {
        return Compiler.buildModule(Compiler.parseSources(List.of(new Compiler.ModelSource("m.pure", text))).model());
    }

    /** The class sources a query of {@code module} reads (phase H). */
    private static ClassSources sources(Compiler.BuiltModule module) {
        PureModelContext ctx = (PureModelContext) module.context();
        return new ClassSources(ctx, new SpecCompiler(ctx), StampedCode.NONE);
    }

    /** A query of {@code classFqn} through {@code mappingFqn}, refused: the refusal's words. */
    private static String refusedQuery(Compiler.BuiltModule module, String mappingFqn, String classFqn) {
        return assertThrows(MappingResolutionException.class,
                () -> sources(module).get(mappingFqn, classFqn, null)).getMessage();
    }

    @Test
    @DisplayName("a column its table does not declare: strict rejects, module poisons the set")
    void unknownColumn() {
        String text = model("[w::DB] PERSON.NAMEX", "PersonFirm");
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertEquals(LegendCompileException.Phase.MODEL, strict.phase());
        // legend-engine's words, a typed record (CompileKind.MISSING), placed at the mapping
        assertTrue(strict.getMessage().contains("Can't find column 'NAMEX'"), strict.getMessage());
        assertEquals("w::M", strict.element());
        Compiler.BuiltModule module = module(text);
        String poison = module.context().mappingPoison("w::M", "w::Person").orElseThrow();
        assertTrue(poison.contains("Can't find column 'NAMEX'"), poison);
        assertTrue(module.context().mappingPoison("w::M", "w::Firm").isEmpty());
        assertTrue(module.context().mappingAssociationPoison("w::M", "w::Emp").isEmpty());
    }

    @Test
    @DisplayName("an association mapping's unknown join: strict rejects, module poisons the association alone")
    void unknownAssociationJoin() {
        String text = model("[w::DB] PERSON.NAME", "PersonFirmX");
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains("AssociationMapping join 'PersonFirmX' not found in db 'w::DB';"
                + " association='w::Emp', mapping=w::M"), strict.getMessage());
        Compiler.BuiltModule module = module(text);
        String poison = module.context().mappingAssociationPoison("w::M", "w::Emp").orElseThrow();
        assertTrue(poison.contains("PersonFirmX"), poison);
        assertTrue(module.context().mappingPoison("w::M", "w::Person").isEmpty());
        assertTrue(module.context().mappingPoison("w::M", "w::Firm").isEmpty());
    }

    @Test
    @DisplayName("a strict build rejects the sets' errors, then the associations', then the columns'")
    void strictOrder() {
        // an unknown column (Person) and an association's unknown join: the join's error, as before the record
        ModelException strict = assertThrows(ModelException.class,
                () -> Compiler.compileModel(model("[w::DB] PERSON.NAMEX", "PersonFirmX")));
        assertTrue(strict.getMessage().contains("PersonFirmX"), strict.getMessage());
    }

    @Test
    @DisplayName("the record runs once every mapping is pre-passed: an include's own error is rejected first")
    void includedMappingsOwnErrorFirst() {
        // the including mapping first: its record reads the include closure, whose association mapping names an
        // association the model lacks; the include's pre-pass refuses that, before any mapping's record
        String text = """
                Class w::C { x: Integer[1]; }
                Class w::D { y: Integer[1]; }
                ###Relational
                Database w::DB ( Table T (X INTEGER) Table U (Y INTEGER) Join J (T.X = U.Y) )
                ###Mapping
                Mapping w::M ( include w::I  w::C : Relational { ~mainTable [w::DB] T x: [w::DB] T.X } )
                Mapping w::I (
                  w::D : Relational { ~mainTable [w::DB] U y: [w::DB] U.Y }
                  w::NoAssoc : Relational { AssociationMapping ( c: [w::DB]@J, d: [w::DB]@J ) }
                )
                """;
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertEquals(LegendCompileException.Phase.MAPPING, strict.phase());
        assertEquals("w::I", strict.element());
        assertTrue(strict.getMessage().contains("Can't find association 'w::NoAssoc'"), strict.getMessage());
    }

    @Test
    @DisplayName("an XStore association mapping of an undeclared association is the model's error, not a gap")
    void undeclaredXStoreAssociation() {
        String text = """
                ###Mapping
                Mapping w::M ( w::A_B: XStore { x: $this.p == $that.q } )
                """;
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertEquals(LegendCompileException.Phase.MAPPING, strict.phase());
        assertTrue(strict.getMessage().contains("Can't find association 'w::A_B'"), strict.getMessage());
        String poison = module(text).context().mappingAssociationPoison("w::M", "w::A_B").orElseThrow();
        assertTrue(poison.contains("Can't find association 'w::A_B'"), poison);
    }

    @Test
    @DisplayName("every line of an association mapping binds its joins: an unknown join on the second line is refused")
    void unknownJoinOnAnAssociationsSecondLine() {
        // the audit of PR #323, M2: the predicate reads the first line alone; legend-engine binds every line's join
        String text = MODEL.formatted("[w::DB] PERSON.NAME", "PersonFirm").replace(
                "staff: [w::DB]@PersonFirm", "staff: [w::DB]@NoSuchJoin");
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains("AssociationMapping join 'NoSuchJoin' not found in db 'w::DB'"),
                strict.getMessage());
    }

    @Test
    @DisplayName("a column read by ~primaryKey, ~groupBy or behind a join is checked, as a property mapping's")
    void unknownColumnsInTheClausesAndBehindAJoin() {
        // the audit of PR #323, M3: these were found only by typing the class function on the compile route, or (a
        // primary key's) never; legend-engine resolves each one ("Can't find column")
        String primaryKey = model("[w::DB] PERSON.NAME", "PersonFirm").replace(
                "~mainTable [w::DB] PERSON name:", "~primaryKey ([w::DB] PERSON.NOPE) ~mainTable [w::DB] PERSON name:");
        String groupBy = model("[w::DB] PERSON.NAME", "PersonFirm").replace(
                "~mainTable [w::DB] PERSON name:", "~groupBy ([w::DB] PERSON.NOPE) ~mainTable [w::DB] PERSON name:");
        String behindAJoin = model("concat([w::DB] PERSON.NAME, [w::DB] @PersonFirm | FIRM.NOPE)", "PersonFirm");
        for (String text : List.of(primaryKey, groupBy, behindAJoin)) {
            ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text), text);
            assertTrue(strict.getMessage().contains("Can't find column 'NOPE'"), strict.getMessage());
        }
    }

    @Test
    @DisplayName("a set with no main table to name or infer: refused at compile where both upstreams refuse it, else a gap")
    void aSetWithNoMainTable() {
        // the second audit of PR #323, M1(b): legend-pure (RelationalInstanceSetImplementationProcessor) and
        // legend-engine (RelationalCompilerExtension) refuse it when they compile the mapping; main compiled it and
        // refused the set when a query used it
        String text = """
                Enum w::Kind { A, B }
                Class w::Person { name: String[1]; kind: w::Kind[0..1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::M (
                  w::Kind : EnumerationMapping KM { A: 'a', B: 'b' }
                  *w::Person : Relational { %s }
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                )
                """;
        for (String set : List.of("firm: [w::DB] @PersonFirm", "")) {
            ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text.formatted(set)),
                    set);
            assertTrue(strict.getMessage().contains("Can't find the main table for class 'Person'. Please specify a"
                    + " main table using the ~mainTable directive."), strict.getMessage());
            assertEquals("w::M", strict.element());
        }
        Compiler.compileModel(text.formatted("~mainTable [w::DB] PERSON firm: [w::DB] @PersonFirm"));
        Compiler.compileModel(text.formatted("name: [w::DB] PERSON.NAME, firm: [w::DB] @PersonFirm"));
        // a column an enumerated expression reads directly: legend-engine counts it and compiles the model (the third
        // audit of PR #323, M1, run on the engine), where legend-pure's reading clears it at the navigation; lite's
        // inference does not read it, so the set is a gap of lite's, as on main, and nothing is refused
        String gap = text.formatted("kind: EnumerationMapping KM: concat([w::DB] PERSON.NAME, [w::DB]"
                + " @PersonFirm | FIRM.LEGAL)");
        Compiler.compileModel(gap);
        // and the set is refused when a query reads the class (the fourth audit of PR #323, nit 3)
        String poison = module(gap).context().mappingPoison("w::M", "w::Person").orElseThrow();
        assertTrue(poison.contains("Relational mapping without ~mainTable, sourceUrl, or an inferable column binding"),
                poison);
    }

    @Test
    @DisplayName("a join between a view and the table it reads is a gap of lite's: the model compiles, the set is refused")
    void aJoinToAViewOfItsOwnTable() {
        // the second audit of PR #323, M1(a): legend-engine compiles the model; lite's view resolution leaves the
        // join's condition reading PERSON alone, which main refused at compile as the model's error
        String text = """
                Class w::Person { name: String[1]; manager: w::Person[0..1]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), MGR_ID INTEGER)
                  View PersonView (id: PERSON.ID PRIMARY KEY, name: PERSON.NAME)
                  Join PersonToView(PERSON.MGR_ID = PersonView.id)
                )
                ###Mapping
                Mapping w::M (
                  *w::Person : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME,
                                            manager: [w::DB] @PersonToView }
                )
                """;
        Compiler.compileModel(text);
        String poison = module(text).context().mappingPoison("w::M", "w::Person").orElseThrow();
        assertTrue(poison.contains("Join 'PersonToView' reads no table other than its source 'PERSON'"), poison);
    }

    @Test
    @DisplayName("an expression reading a table it never joins is a gap of lite's: the model compiles, the set is refused")
    void expressionReadingAnUnjoinedTable() {
        // legend-engine 4.145.0 compiles such a model (the record's probe expression-unjoined-table.pure)
        String text = model("concat([w::DB] PERSON.NAME, [w::DB] FIRM.LEGAL)", "PersonFirm");
        Compiler.compileModel(text);
        String poison = module(text).context().mappingPoison("w::M", "w::Person").orElseThrow();
        assertTrue(poison.contains("ColumnRef references table 'FIRM' not in scope"), poison);
    }

    // ====================================================================
    // A module build hands each mapping's expansion only what its includes' records accepted (the normalizer on
    // demand, step 2a): an include walled whole, or an include's refused set, takes no part in the including
    // mapping, which still compiles; a class it took from them is refused in that refusal's words
    // ====================================================================

    @Test
    @DisplayName("an include walled whole: the including mapping compiles, a class it took from it is refused in its words")
    void anIncludeWalledWhole() {
        // the user's follow-up to PR #323, 2026-12-17, and the audits of PR #330: the including mapping's view hoisted
        // the walled include's association mapping and met the injection's assertion (AssociationSynthesis#1), which
        // failed the whole module build; a query through the includer read "includes unknown mapping"
        String text = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Inner (
                  *w::Person : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  w::NoSuchAssoc : Relational { AssociationMapping ( firm: [w::DB]@PersonFirm,
                                                                    staff: [w::DB]@PersonFirm ) }
                )
                Mapping w::Outer (
                  include w::Inner
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                )
                """;
        String refusal = "Can't find association 'w::NoSuchAssoc'";
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains(refusal), strict.getMessage());
        assertEquals("w::Inner", strict.element());
        Compiler.BuiltModule module = module(text);
        assertTrue(String.valueOf(module.walls().get("w::Inner")).contains(refusal), module.walls().toString());
        assertFalse(module.walls().containsKey("w::Outer"), module.walls().toString());
        assertTrue(module.context().findMapping("w::Outer").orElseThrow().includes().isEmpty(),
                "the walled include gives nothing, and is left out");
        assertNotNull(sources(module).get("w::Outer", "w::Firm", null), "its own set runs");
        String words = refusedQuery(module, "w::Outer", "w::Person");
        assertTrue(words.contains("class 'w::Person' is not mapped in mapping 'w::Outer' (the included mapping"
                + " 'w::Inner' is refused: " + refusal), words);
    }

    @Test
    @DisplayName("a diamond over an include walled whole: the including mappings compile, the class refused in its words")
    void aDiamondOverAnIncludeWalledWhole() {
        // the first audit of PR #331, P6: main failed the whole module build on the assertion (AssociationSynthesis#1)
        String text = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Inner (
                  *w::Person : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  w::NoSuchAssoc : Relational { AssociationMapping ( firm: [w::DB]@PersonFirm,
                                                                    staff: [w::DB]@PersonFirm ) }
                )
                Mapping w::Mid1 ( include w::Inner )
                Mapping w::Mid2 (
                  include w::Inner
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                )
                Mapping w::Outer ( include w::Mid1 include w::Mid2 )
                """;
        Compiler.BuiltModule module = module(text);
        assertEquals(java.util.Set.of("w::Inner"), module.walls().keySet(), module.walls().toString());
        assertNotNull(sources(module).get("w::Outer", "w::Firm", null), "Mid2's own set runs through w::Outer");
        String words = refusedQuery(module, "w::Outer", "w::Person");
        assertTrue(words.contains("(the included mapping 'w::Inner' is refused: Can't find association"), words);
    }

    @Test
    @DisplayName("an include's refused set: the including mapping compiles, the class is refused in the set's words")
    void anIncludesRefusedSet() {
        String text = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                )
                ###Mapping
                Mapping w::Inner (
                  *w::Person : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAMEX }
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                )
                Mapping w::Outer ( include w::Inner )
                """;
        String refusal = "Can't find column 'NAMEX'";
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains(refusal), strict.getMessage());
        assertEquals("w::Inner", strict.element());
        Compiler.BuiltModule module = module(text);
        assertTrue(module.walls().isEmpty(), module.walls().toString());
        assertNotNull(sources(module).get("w::Outer", "w::Firm", null), "the include's accepted set runs through it");
        for (String mapping : List.of("w::Inner", "w::Outer")) {
            String words = refusedQuery(module, mapping, "w::Person");
            assertTrue(words.contains("class 'w::Person' is not mapped in mapping '" + mapping + "' ("), words);
            assertTrue(words.contains(refusal), words);
        }
    }

    @Test
    @DisplayName("an include's refused set named by id (a union member, a pin, an Inline): main's answers, never a part")
    void anIncludesRefusedSetNamedById() {
        // the first audit of PR #331, M2, M3 and S2: the include closure is read as written, so a reference by set id
        // finds the set its include refused, as on main, and the query that needs it is refused; never a union's
        // other arm alone, a set found elsewhere in the model, or "unknown setId"
        String union = """
                Class w::Person { name: String[1]; }
                ###Relational
                Database w::DB ( Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100)) )
                ###Mapping
                Mapping w::Inner (
                  w::Person[p1] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAMEX }
                  w::Person[p2] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                )
                Mapping w::Outer (
                  include w::Inner
                  *w::Person : Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(p1, p2) }
                )
                """;
        Compiler.BuiltModule unionModule = module(union);
        assertTrue(unionModule.walls().isEmpty(), unionModule.walls().toString());
        String member = refusedQuery(unionModule, "w::Outer", "w::Person");
        assertTrue(member.contains("names member set 'p1', which mapping 'w::Outer' and its includes do not bind"),
                member);
        // a pin to it: a query that does not navigate the pinned property runs, as on main
        String pin = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Inner (
                  *w::Firm[f1] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGALX }
                )
                Mapping w::Outer (
                  include w::Inner
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME,
                                               firm[f1]: [w::DB]@PersonFirm }
                )
                """;
        Compiler.BuiltModule pinModule = module(pin);
        assertNotNull(sources(pinModule).get("w::Outer", "w::Person", null), "Person runs through w::Outer");
        String firm = refusedQuery(pinModule, "w::Outer", "w::Firm");
        assertTrue(firm.contains("class 'w::Firm' is not mapped in mapping 'w::Outer' (Can't find column 'LEGALX')"),
                firm);
        // an Inline splice of it: refused for the include's own fault, as on main
        String inline = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Inner (
                  w::Firm[f1] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGALX }
                )
                Mapping w::Outer (
                  include w::Inner
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME,
                                               firm () Inline[f1] }
                )
                """;
        Compiler.BuiltModule inlineModule = module(inline);
        RuntimeException spliced = assertThrows(RuntimeException.class,
                () -> sources(inlineModule).get("w::Outer", "w::Person", null));
        assertTrue(spliced.getMessage().contains("LEGALX") && !spliced.getMessage().contains("unknown setId"),
                spliced.getMessage());
    }

    @Test
    @DisplayName("an include's refused association mapping: refused through the including mapping in its words")
    void anIncludesRefusedAssociation() {
        // main's including mapping read the include's association mapping as written and injected its navigation
        String text = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Inner (
                  *w::Person : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                  w::Emp : Relational { AssociationMapping ( firm: [w::DB]@NoSuchJoin, staff: [w::DB]@NoSuchJoin ) }
                )
                Mapping w::Outer ( include w::Inner )
                """;
        String refusal = "AssociationMapping join 'NoSuchJoin' not found in db 'w::DB'; association='w::Emp',"
                + " mapping=w::Inner";
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains(refusal), strict.getMessage());
        assertEquals("w::Inner", strict.element());
        Compiler.BuiltModule module = module(text);
        assertTrue(module.walls().isEmpty(), module.walls().toString());
        for (String mapping : List.of("w::Inner", "w::Outer")) {
            String poison = module.context().mappingAssociationPoison(mapping, "w::Emp").orElseThrow();
            assertTrue(poison.contains(refusal), poison);
            assertNotNull(sources(module).get(mapping, "w::Person", null), "Person still runs through " + mapping);
            assertNotNull(sources(module).get(mapping, "w::Firm", null), "Firm still runs through " + mapping);
        }
    }

    @Test
    @DisplayName("an embedded block on an undeclared class the record stops before: left to the gap, as on main")
    void anEmbeddedBlockTheRecordStopsBefore() {
        // the record walks a ~groupBy set's keys, not its property mappings (the expansion reads the grouped row), so
        // its embedded block on an undeclared class is refused by nothing in the record: the set is left as it was,
        // a gap of lite's in a module build, the class's own error in phase F in a strict one (CI's corpus on PR #331
        // met this shape, an unresolved class name, in groupByTestMapping)
        String text = """
                Class w::Address { street: String[1]; }
                Class w::Firm { legal: String[1]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), STREET VARCHAR(100))
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                )
                ###Mapping
                Mapping w::M (
                  *w::Firm : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                  *w::Nobody : Relational { ~groupBy ([w::DB] PERSON.NAME) ~mainTable [w::DB] PERSON
                                            name: [w::DB] PERSON.NAME, address ( street: [w::DB] PERSON.STREET ) }
                )
                """;
        ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(text));
        assertTrue(strict.getMessage().contains("Unknown type: 'w::Nobody'"), strict.getMessage());
        Compiler.BuiltModule module = module(text);
        assertTrue(module.walls().isEmpty(), module.walls().toString());
        String gap = module.context().mappingPoison("w::M", "w::Nobody").orElseThrow();
        assertTrue(gap.contains("is not supported under ~groupBy"), gap);
        assertNotNull(sources(module).get("w::M", "w::Firm", null), "Firm still runs");
    }

    @Test
    @DisplayName("an embedded block on an undeclared class: its set refused alone, never an internal error")
    void anEmbeddedBlockOfAnUndeclaredClass() {
        // the audits of PR #330: the view's injection anchors an association's end on an embedded block's owner and
        // asserted the owner class resolves (AssociationSynthesis#1), before the record refused the set; now the
        // record refuses such a set before its view, which reads only the sets it accepts
        String refusal = "Embedded PM 'addr' on 'w::Ghost' but owner class unknown; mapping=";
        // an association anchored by set ids (the assertion's path), and a plain one
        String setIds = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::M (
                  *w::Ghost[g] : Relational { ~mainTable [w::DB] PERSON addr ( street: [w::DB] PERSON.NAME ) }
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  *w::Firm[f] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                  w::Emp : Relational { AssociationMapping ( firm[p, f]: [w::DB]@PersonFirm,
                                                            staff[f, p]: [w::DB]@PersonFirm ) }
                )
                """;
        String plain = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::M (
                  *w::Ghost[g] : Relational { ~mainTable [w::DB] PERSON addr ( street: [w::DB] PERSON.NAME ) }
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  *w::Firm[f] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                  w::Emp : Relational { AssociationMapping ( firm: [w::DB]@PersonFirm, staff: [w::DB]@PersonFirm ) }
                )
                """;
        // an end class with no set of its own (Firm): the injection looks for an embedded block to anchor it on, and
        // reads every set's embedded blocks, the Ghost set's first (main failed there on the assertion)
        String noFirmSet = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::M (
                  *w::Ghost[g] : Relational { ~mainTable [w::DB] PERSON addr ( street: [w::DB] PERSON.NAME ) }
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  w::Emp : Relational { AssociationMapping ( firm[p, f]: [w::DB]@PersonFirm,
                                                            staff[f, p]: [w::DB]@PersonFirm ) }
                )
                """;
        // and the Ghost set under ~groupBy, whose embedded block the record does not walk (the first audit of PR #331,
        // on its second commit): the anchor walk reads the record's binding of the set's class, none, and skips it
        String noFirmSetGrouped = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::M (
                  *w::Ghost[g] : Relational { ~groupBy ([w::DB] PERSON.NAME) ~mainTable [w::DB] PERSON
                                              addr ( street: [w::DB] PERSON.NAME ) }
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  w::Emp : Relational { AssociationMapping ( firm[p, f]: [w::DB]@PersonFirm,
                                                            staff[f, p]: [w::DB]@PersonFirm ) }
                )
                """;
        ModelException grouped = assertThrows(ModelException.class, () -> Compiler.compileModel(noFirmSetGrouped));
        assertTrue(grouped.getMessage().contains("w::Ghost"), grouped.getMessage());
        Compiler.BuiltModule groupedModule = module(noFirmSetGrouped);
        assertTrue(groupedModule.walls().isEmpty(), groupedModule.walls().toString());
        assertNotNull(sources(groupedModule).get("w::M", "w::Person", null), "Person still runs");
        ModelException noFirm = assertThrows(ModelException.class, () -> Compiler.compileModel(noFirmSet));
        assertTrue(noFirm.getMessage().contains(refusal + "w::M"), noFirm.getMessage());
        Compiler.BuiltModule noFirmModule = module(noFirmSet);
        assertTrue(noFirmModule.walls().isEmpty(), noFirmModule.walls().toString());
        String ghost = noFirmModule.context().mappingPoison("w::M", "w::Ghost").orElseThrow();
        assertTrue(ghost.contains(refusal + "w::M"), ghost);
        assertNotNull(sources(noFirmModule).get("w::M", "w::Person", null), "Person still runs");
        for (String one : List.of(setIds, plain)) {
            ModelException strict = assertThrows(ModelException.class, () -> Compiler.compileModel(one));
            assertTrue(strict.getMessage().contains(refusal + "w::M"), strict.getMessage());
            Compiler.BuiltModule module = module(one);
            assertTrue(module.walls().isEmpty(), module.walls().toString());
            String poison = module.context().mappingPoison("w::M", "w::Ghost").orElseThrow();
            assertTrue(poison.contains(refusal + "w::M"), poison);
            assertNotNull(sources(module).get("w::M", "w::Person", null), "Person still runs");
            assertTrue(module.context().mappingAssociationPoison("w::M", "w::Emp").isEmpty(), "and its association");
        }
        // an include, written after the mapping that includes it: a strict build rejects the include's own error
        // first (main's record of the includer read the include's set and failed on the assertion); in a module build
        // the include's set is refused, and the including mapping, whose association reads the include's sets,
        // compiles without it
        String included = """
                Class w::Person { name: String[1]; }
                Class w::Firm { legal: String[1]; }
                Association w::Emp { firm: w::Firm[0..1]; staff: w::Person[*]; }
                ###Relational
                Database w::DB (
                  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
                  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
                  Join PersonFirm(PERSON.FIRM_ID = FIRM.ID)
                )
                ###Mapping
                Mapping w::Outer (
                  include w::Inner
                  w::Emp : Relational { AssociationMapping ( firm[p, f]: [w::DB]@PersonFirm,
                                                            staff[f, p]: [w::DB]@PersonFirm ) }
                )
                Mapping w::Inner (
                  *w::Ghost[g] : Relational { ~mainTable [w::DB] PERSON addr ( street: [w::DB] PERSON.NAME ) }
                  *w::Person[p] : Relational { ~mainTable [w::DB] PERSON name: [w::DB] PERSON.NAME }
                  *w::Firm[f] : Relational { ~mainTable [w::DB] FIRM legal: [w::DB] FIRM.LEGAL }
                )
                """;
        // and with a plain association mapping in the including mapping (the first audit of PR #330's nit 2)
        String includedPlain = included.replace("firm[p, f]: [w::DB]@PersonFirm,", "firm: [w::DB]@PersonFirm,")
                .replace("staff[f, p]: [w::DB]@PersonFirm", "staff: [w::DB]@PersonFirm");
        for (String one : List.of(included, includedPlain)) {
            ModelException first = assertThrows(ModelException.class, () -> Compiler.compileModel(one));
            assertTrue(first.getMessage().contains(refusal + "w::Inner"), first.getMessage());
            assertEquals("w::Inner", first.element());
            Compiler.BuiltModule module = module(one);
            assertTrue(module.walls().isEmpty(), module.walls().toString());
            for (String mapping : List.of("w::Inner", "w::Outer")) {
                String words = refusedQuery(module, mapping, "w::Ghost");
                assertTrue(words.contains(refusal + "w::Inner"), words);
                assertNotNull(sources(module).get(mapping, "w::Person", null),
                        "Person still runs through " + mapping);
            }
            assertTrue(module.context().mappingAssociationPoison("w::Outer", "w::Emp").isEmpty(),
                    "the association too");
        }
    }
}
