// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.Compiler;
import com.legend.error.CompileKind;
import com.legend.error.ModelException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * THE RELATIONAL MAPPING RULES LEGEND-ENGINE HOLDS AT COMPILE, which lite let through until 2026-12-19: its own
 * compile tests ({@code TestRelationalCompilationFromGrammar} at the pin, 4.145.0), run through the real engine,
 * legend-pure and lite ({@code docs/records/normalizer-on-demand-2026-12-16/probes/engine-compile-tests}). Each model
 * is in that test's shape (a model that compiles, and the swap that breaks it), and each sentence the engine's:
 * <ul>
 *   <li>{@code testInnerJoinReferenceInRelationalMapping}: a property's first join written with a join type;</li>
 *   <li>{@code testFaultyRelationalMapping}, call 4: an association mapping's line naming a property the association
 *       does not have;</li>
 *   <li>{@code testFaultyRelationalMapping}, call 8: a line inside an embedded mapping naming a property its class
 *       does not have.</li>
 * </ul>
 * The model's errors, raised when the mapping is built, used or not, on every edition.
 */
class EngineRelationalRulesTest {

    private static ModelException refused(String model) {
        return assertThrows(ModelException.class, () -> Compiler.compileModel(model));
    }

    /** {@code model} with each of {@code swaps}' first texts replaced by its second: every first text is in it. */
    private static String with(String model, String... swaps) {
        String text = model;
        for (int i = 0; i < swaps.length; i += 2) {
            assertTrue(text.contains(swaps[i]), "the model has no " + swaps[i]);
            text = text.replace(swaps[i], swaps[i + 1]);
        }
        return text;
    }

    // ---- a property's first join (testInnerJoinReferenceInRelationalMapping)

    /** The test's call 1, which legend-engine compiles: a join type on the chain's second join. */
    private static final String JOIN_TYPES = """
            Class simple::Person
            {
              firstName: String[1];
              lastName: String[1];
              age: Integer[1];
            }

            Class simple::Firm
            {
              employees: simple::Person[*];
              legalName: String[1];
            }

            ###Relational
            Database simple::dbInc
            (
              Table personTable
              (
                ID INTEGER PRIMARY KEY,
                FIRSTNAME VARCHAR(200),
                LASTNAME VARCHAR(200),
                AGE INTEGER,
                ADDRESSID INTEGER,
                FIRMID INTEGER,
                MANAGERID INTEGER
              )
              Table firmTable
              (
                ID INTEGER PRIMARY KEY,
                LEGALNAME VARCHAR(200),
                ADDRESSID INTEGER,
                CEOID INTEGER
              )
              Table PersonToFirm(PERSONID INT PRIMARY KEY, FIRMID INT PRIMARY KEY)
              Join Firm_Person(firmTable.ID = personTable.FIRMID)
              Join Person_PersonFirm(personTable.ID = PersonToFirm.PERSONID)
              Join Firm_PersonFirm(firmTable.ID = PersonToFirm.FIRMID)
            )

            ###Mapping
            Mapping simple::simpleRelationalMappingInc
            (
              simple::Person: Relational
              {
                ~mainTable [simple::dbInc]personTable
                firstName: [simple::dbInc]personTable.FIRSTNAME
              }
              simple::Firm[simple_Firm]: Relational
              {
                ~mainTable [simple::dbInc]firmTable
                employees: [simple::dbInc] @Firm_PersonFirm > (INNER) [simple::dbInc] @Person_PersonFirm
              }
            )
            """;

    private static final String CHAIN =
            "employees: [simple::dbInc] @Firm_PersonFirm > (INNER) [simple::dbInc] @Person_PersonFirm";

    @Test
    @DisplayName("a join type on a later join of a chain compiles")
    void aJoinTypeOnALaterJoinCompiles() {
        assertNotNull(Compiler.compileModel(JOIN_TYPES));
    }

    @Test
    @DisplayName("a join type on a property's first join is refused, in legend-engine's words")
    void aJoinTypeOnTheFirstJoinIsRefused() {
        for (String line : new String[] {
                // the test's call 2, as it writes it
                "employees: [simple::dbInc] (INNER) @Firm_Person > (INNER) [simple::dbInc] @Firm_Person",
                // the chain that compiles, its first join typed
                "employees: [simple::dbInc] (INNER) @Firm_PersonFirm > (INNER) [simple::dbInc] @Person_PersonFirm",
                // a single join
                "employees: [simple::dbInc] (OUTER) @Firm_Person"}) {
            ModelException e = refused(with(JOIN_TYPES, CHAIN, line));
            assertEquals(CompileKind.FIRST_JOIN_TYPED, e.kind(), line + ": " + e.getMessage());
            assertTrue(e.getMessage().contains("Do not support specifying join type for the first join in the"
                    + " classMapping."), e.getMessage());
            assertEquals("simple::simpleRelationalMappingInc", e.element());
        }
    }

    @Test
    @DisplayName("a typed first join of a column read through joins is refused too")
    void aTypedFirstJoinBeforeAColumnIsRefused() {
        ModelException e = refused(with(JOIN_TYPES, "  legalName: String[1];\n",
                "  legalName: String[1];\n  firstEmployee: String[0..1];\n",
                CHAIN, CHAIN + ",\n    firstEmployee: [simple::dbInc] (INNER) @Firm_Person | personTable.FIRSTNAME"));
        assertEquals(CompileKind.FIRST_JOIN_TYPED, e.kind(), e.getMessage());
    }

    // ---- an association mapping's lines and an embedded mapping's (testFaultyRelationalMapping, calls 4 and 8)

    private static final String FIRM = """
            Class model::Person
            {
              firstName: String[1];
            }

            Class model::LegalEntity
            {
              legalName: String[1];
            }

            Class model::Firm extends model::LegalEntity
            {
              employee: model::Person[0..1];
            }

            Association model::Employment
            {
              firm: model::Firm[0..1];
              employees: model::Person[*];
            }

            ###Relational
            Database model::relational::tests::dbInc
            (
              Table personTable (ID INT PRIMARY KEY, FIRSTNAME VARCHAR(200), FIRMID INT)
              Table firmTable (ID INT PRIMARY KEY, LEGALNAME VARCHAR(200))
              Join Firm_Person(firmTable.ID = personTable.FIRMID)
            )

            ###Mapping
            Mapping model::myRelationalMapping
            (
              model::Person: Relational
              {
                firstName: [model::relational::tests::dbInc]personTable.FIRSTNAME
              }
              model::Firm: Relational
              {
                legalName: [model::relational::tests::dbInc]firmTable.LEGALNAME,
                employee(
                   firstName: [model::relational::tests::dbInc]@Firm_Person| personTable.FIRSTNAME
                )
              }
              model::Employment : Relational
              {
                 AssociationMapping
                 (
                    employees : [model::relational::tests::dbInc]@Firm_Person,
                    firm : [model::relational::tests::dbInc]@Firm_Person
                 )
              }
            )
            """;

    @Test
    @DisplayName("the association mapping and the embedded mapping, each line a property of its own, compile")
    void theCleanModelCompiles() {
        assertNotNull(Compiler.compileModel(FIRM));
    }

    @Test
    @DisplayName("an association mapping's line naming a property the association does not have is refused")
    void anUnknownAssociationPropertyIsRefused() {
        ModelException e = refused(with(FIRM, "        employees : [model::relational::tests::dbInc]@Firm_Person,",
                "        missingAssociationProperty : [model::relational::tests::dbInc]@Firm_Person,"));
        assertEquals(CompileKind.MISSING_ASSOCIATION_PROPERTY, e.kind(), e.getMessage());
        assertTrue(e.getMessage().contains("Can't find property 'missingAssociationProperty' in association"
                + " 'model::Employment'"), e.getMessage());
        assertEquals("model::myRelationalMapping", e.element());
    }

    @Test
    @DisplayName("a line inside an embedded mapping naming a property its class does not have is refused")
    void anUnknownEmbeddedPropertyIsRefused() {
        ModelException e = refused(with(FIRM,
                "       firstName: [model::relational::tests::dbInc]@Firm_Person| personTable.FIRSTNAME",
                "       missingEmbeddedProperty: [model::relational::tests::dbInc]@Firm_Person| personTable.FIRSTNAME"));
        assertEquals(CompileKind.MISSING_PROPERTY_IN_HIERARCHY, e.kind(), e.getMessage());
        assertTrue(e.getMessage().contains("Can't find property 'missingEmbeddedProperty' in [Person, Any]"),
                e.getMessage());
        assertEquals("model::myRelationalMapping", e.element());
    }
}
