// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A positional cut before a projection through a MILESTONED to-many association ({@code $o.product(date)}): the cut
 * counts the orders, and each order's projection gives one row per product in its window (CutBeforeFanOut). With the
 * date read off another navigation ({@code $o.product($o.orderDetails.settlementDate)}) the window is a filter over
 * the joined frame (TemporalFrame#applyOuterNavDateFilters): it applies above the cut, where the product's join is.
 * 2026-12-20: each case gave one row for two, and with the cut moving for dated heads, the navigation-dated case
 * refused ("outer-nav milestoning window column 'product_from_z' is not on the outer frame") until its window moved.
 */
class CutBeforeFanOutTemporalTest {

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
            ###Runtime
            Runtime c::RT { mappings: [c::M]; }
            """;

    private static Sessions.Session conn;

    @BeforeAll
    static void setUp() {
        conn = TestBackends.platform().openSession();
        try (Fixture st = Fixture.on(conn)) {
            st.execute("CREATE TABLE COrderT (ID INTEGER, orderDate DATE)");
            st.execute("INSERT INTO COrderT VALUES (1, DATE '2015-03-01'), (2, DATE '2015-08-01')");
            st.execute("CREATE TABLE CDetailT (OID INTEGER, settlementDate DATE)");
            st.execute("INSERT INTO CDetailT VALUES (1, DATE '2015-03-01'), (2, DATE '2015-08-01')");
            st.execute("CREATE TABLE CProdT (ID INTEGER, OID INTEGER, name VARCHAR, from_z DATE, thru_z DATE)");
            // order 1 at 2015-03-01: P (its first version) and Q; order 2 at 2015-08-01: R
            st.execute("INSERT INTO CProdT VALUES"
                    + " (1, 1, 'P', DATE '2015-01-01', DATE '2015-07-01'),"
                    + " (2, 1, 'P2', DATE '2015-07-01', DATE '9999-12-31'),"
                    + " (3, 1, 'Q', DATE '2015-01-01', DATE '9999-12-31'),"
                    + " (4, 2, 'R', DATE '2015-01-01', DATE '9999-12-31')");
        }
    }

    @AfterAll
    static void tearDown() {
        conn.close();
    }

    private List<String> rows(String query) {
        String sql = ResolvedSql.of(MODEL, query);
        List<String> rows = new ArrayList<>();
        try (Fixture st = Fixture.on(conn); Fixture.Read rs = st.read(sql)) {
            int n = rs.columns().size();
            while (rs.next()) {
                StringBuilder b = new StringBuilder();
                for (int i = 1; i <= n; i++) {
                    b.append(i > 1 ? "|" : "").append(rs.value(i));
                }
                rows.add(b.toString());
            }
        }
        rows.sort(null);
        return rows;
    }

    @Test
    @DisplayName("take before a to-many navigation dated by another navigation: the first order's products in its window")
    void takeThenNavDatedToManyProject() {
        assertEquals(List.of("1|P", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.product($o.orderDetails.settlementDate->toOne()).name], ['id', 'name'])"
                + "->from(c::M, c::RT)"));
    }

    @Test
    @DisplayName("take before a to-many navigation dated by the row's own column: the first order's products in its window")
    void takeThenRowDatedToManyProject() {
        assertEquals(List.of("1|P", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.product($o.orderDate->toOne()).name], ['id', 'name'])"
                + "->from(c::M, c::RT)"));
    }

    @Test
    @DisplayName("take before a to-many navigation at a literal date: the first order's products at that date")
    void takeThenLiteralDatedToManyProject() {
        assertEquals(List.of("1|P", "1|Q"), rows("c::Order.all()->sortBy(o|$o.id)->take(1)"
                + "->project([o|$o.id, o|$o.product(%2015-03-01).name], ['id', 'name'])"
                + "->from(c::M, c::RT)"));
    }
}
