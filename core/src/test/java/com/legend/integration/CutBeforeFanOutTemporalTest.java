// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.error.MappingResolutionException;
import com.legend.exec.Sessions;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A positional cut before a projection through a MILESTONED to-many association ({@code $o.product(date)}): the cut
 * counts the orders, and each order's projection gives one row per product in its window, one row with an empty cell
 * when none is (resolver/CutBeforeFanOut, register {@code class-cut-before-project}). Dated by the row's own column, a
 * literal or all versions, the window rides the product's join, which follows the cut. Dated by ANOTHER navigation's
 * value ({@code $o.product($o.orderDetails.settlementDate)}) the window is a filter over the joined rows
 * (TemporalFrame#applyOuterNavDateFilters), which drops an order with no product in it (register
 * {@code navigation-dated-window-drops-object}): after a cut, where the projection spreads a to-many, that shape is
 * refused by name (the user, 2026-12-20: "Yes keep the everyday shapes and refuse the rare ones"; "Yes know diff"); a
 * TO-ONE property so dated spreads nothing, so after a cut its window drops the order before the cut counts. The rows
 * are the connection's declared test data, loaded by the plan.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class CutBeforeFanOutTemporalTest {

    // order 1 at 2015-03-01: P (its first version) and Q in its window; order 2 at 2015-08-01: R. The text spells the
    // platform's database, so the reference parser reads it whole; run names the lane's.
    private static final String MODEL = """
            Class c::Order { id: Integer[1]; orderDate: StrictDate[0..1]; orderDetails: c::Detail[*]; }
            Class c::Detail { settlementDate: StrictDate[1]; }
            Class <<temporal.businesstemporal>> c::Product { name: String[1]; }
            Association c::OrderProduct { product: c::Product[*]; order: c::Order[0..1]; }
            ###Relational
            Database c::DB (
              Table COrderT (ID INTEGER PRIMARY KEY, orderDate DATE)
              Table CDetailT (OID INTEGER PRIMARY KEY, settlementDate DATE)
              Join OD (COrderT.ID = CDetailT.OID)
              Table CProdT (
                milestoning( business(BUS_FROM=from_z, BUS_THRU=thru_z) )
                ID INTEGER PRIMARY KEY, OID INTEGER, name VARCHAR(64), from_z DATE, thru_z DATE )
              Join OP (COrderT.ID = CProdT.OID)
            )
            ###Mapping
            Mapping c::M (
              *c::Order : Relational { ~mainTable [c::DB] COrderT
                id: COrderT.ID, orderDate: COrderT.orderDate, orderDetails: [c::DB]@OD }
              *c::Detail : Relational { ~mainTable [c::DB] CDetailT
                settlementDate: CDetailT.settlementDate }
              *c::Product : Relational { ~mainTable [c::DB] CProdT
                name: CProdT.name }
              c::OrderProduct : Relational { AssociationMapping ( product: [c::DB]@OP, order: [c::DB]@OP ) }
            )
            ###Connection
            RelationalDatabaseConnection c::C
            {
              store: c::DB;
              type: DuckDB;
              specification: LocalH2 { testDataSetupCSV: 'default\\nCOrderT\\nID,orderDate\\n1,2015-03-01\\n2,2015-08-01\\n-----\\ndefault\\nCDetailT\\nOID,settlementDate\\n1,2015-03-01\\n2,2015-08-01\\n-----\\ndefault\\nCProdT\\nID,OID,name,from_z,thru_z\\n1,1,P,2015-01-01,2015-07-01\\n2,1,P2,2015-07-01,9999-12-31\\n3,1,Q,2015-01-01,9999-12-31\\n4,2,R,2015-01-01,9999-12-31\\n'; };
              auth: DefaultH2;
            }
            ###Runtime
            Runtime c::RT { mappings: [ c::M ]; connections: [ c::DB: [ environment: c::C ] ]; }
            """;

    private Sessions.Session connection;

    @BeforeEach
    void setUp() {
        connection = LaneFloor.backend().openSession();
    }

    @AfterEach
    void tearDown() {
        if (connection != null && !Sessions.closed(connection)) {
            connection.close();
        }
    }

    // the round-2 audit's data (PR #393): order 1 at 2014-01-01 has no product in its window (P from 2015-01-01 to
    // 2015-07-01); order 2 at 2015-08-01: R; order 3 at 2015-09-01: S
    private static final String ONE_OUTSIDE_ITS_WINDOW = "default\\nCOrderT\\nID,orderDate\\n1,2014-01-01\\n2,2015-08-01"
            + "\\n3,2015-09-01\\n-----\\ndefault\\nCDetailT\\nOID,settlementDate\\n1,2014-01-01\\n2,2015-08-01\\n3,2015-09-01"
            + "\\n-----\\ndefault\\nCProdT\\nID,OID,name,from_z,thru_z\\n1,1,P,2015-01-01,2015-07-01"
            + "\\n2,2,R,2015-01-01,9999-12-31\\n3,3,S,2015-01-01,9999-12-31\\n";

    private static final String NAV_DATED = "->project([o|$o.id, o|$o.product($o.orderDetails.settlementDate->toOne())"
            + ".name], ['id', 'name'])";

    /** {@code query}'s rows on the lane's database over the model's own data, each "id|name", sorted. */
    private List<String> rows(String query) {
        return rows(MODEL, query);
    }

    /** {@code query}'s rows over the round-2 audit's data. */
    private List<String> rowsOneOutsideItsWindow(String query) {
        return rows(oneOutsideItsWindow(MODEL), query);
    }

    /** {@code model} over the round-2 audit's data. */
    private static String oneOutsideItsWindow(String model) {
        return model.replaceFirst("testDataSetupCSV: '[^']*'",
                java.util.regex.Matcher.quoteReplacement("testDataSetupCSV: '" + ONE_OUTSIDE_ITS_WINDOW + "'"));
    }

    private List<String> rows(String model, String query) {
        Lean.Result r = Lean.established(model.replace("type: DuckDB;", "type: " + LaneFloor.backend().type() + ";"),
                query, "c::RT", connection);
        return r.rows().stream().map(row -> row.get(0) + "|" + row.get(1)).sorted().toList();
    }

    @Test
    @DisplayName("refused: take before a to-many navigation dated by another navigation's value")
    void takeThenNavDatedToManyProjectIsRefused() {
        MappingResolutionException e = assertThrows(MappingResolutionException.class,
                () -> rows("c::Order.all()->sortBy(o|$o.id)->take(1)" + NAV_DATED));
        assertTrue(e.getMessage().contains("the to-many 'product' then gives a row for each of its elements"),
                e.getMessage());
        assertTrue(e.getMessage().contains("'product' is a milestoned property dated by another navigation's value"),
                e.getMessage());
    }

    @Test
    @DisplayName("no cut, a to-many navigation dated by another navigation: an order with no product in its window is"
            + " dropped (register navigation-dated-window-drops-object)")
    void navigationDatedWindowDropsTheObject() {
        // Pure: 1|null, 2|R, 3|S -- the window in the outer WHERE drops order 1 (a known difference, the user,
        // 2026-12-20: "Yes know diff")
        assertEquals(List.of("2|R", "3|S"), rowsOneOutsideItsWindow("c::Order.all()->sortBy(o|$o.id)" + NAV_DATED));
    }

    @Test
    @DisplayName("take before a TO-ONE navigation dated by another navigation: nothing spreads, so it is not refused;"
            + " the window drops the order with no product in it before the cut counts (register"
            + " navigation-dated-window-drops-object)")
    void takeThenToOneNavigationDatedCountsAfterTheDrop() {
        // Pure: 1|null, 2|R -- the drop comes before the cut, so the cut counts orders 2 and 3
        assertEquals(List.of("2|R", "3|S"), rows(oneOutsideItsWindow(MODEL.replace("product: c::Product[*];",
                "product: c::Product[0..1];")), "c::Order.all()->sortBy(o|$o.id)->take(2)" + NAV_DATED));
    }

    @Test
    @DisplayName("take before a to-many navigation dated by the row's own column or a literal: an order with no product"
            + " in its window keeps one row, its cell empty")
    void takeThenRowOrLiteralDatedKeepsTheObject() {
        assertEquals(List.of("1|null", "2|R"), rowsOneOutsideItsWindow("c::Order.all()->sortBy(o|$o.id)->take(2)"
                + "->project([o|$o.id, o|$o.product($o.orderDate->toOne()).name], ['id', 'name'])"));
        assertEquals(List.of("1|null", "2|R"), rowsOneOutsideItsWindow("c::Order.all()->sortBy(o|$o.id)->take(2)"
                + "->project([o|$o.id, o|$o.product(%2015-08-01).name], ['id', 'name'])"));
    }

    @Test
    @DisplayName("take before all the versions of a to-many navigation: the first order's every version")
    void takeThenAllVersionsProject() {
        assertEquals(List.of("1|P", "1|P2", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.productAllVersions.name], ['id', 'name'])"));
    }

    @Test
    @DisplayName("take before a to-many navigation dated by the row's own column: the first order's products in its window")
    void takeThenRowDatedToManyProject() {
        assertEquals(List.of("1|P", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.product($o.orderDate->toOne()).name], ['id', 'name'])"));
    }

    @Test
    @DisplayName("take before a to-many navigation at a literal date: the first order's products at that date")
    void takeThenLiteralDatedToManyProject() {
        assertEquals(List.of("1|P", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.product(%2015-03-01).name], ['id', 'name'])"));
    }
}
