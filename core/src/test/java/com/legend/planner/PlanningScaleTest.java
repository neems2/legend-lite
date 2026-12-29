// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.Compiler;
import com.legend.TypedQuery;
import com.legend.compiler.element.ModelContext;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;

/**
 * PLANNING GROWS AS THE QUERY GROWS, NO FASTER: each shape is planned at one size and at twice it, and neither what
 * planning allocates nor the SQL's length may grow by more than the shape's ceiling. Twice is a query planned in time
 * that follows its size; four times is a walk made again at each level of it.
 *
 * <p>Allocation is counted, not time: it comes out the same to a part in a thousand on a busy machine, and a walk made
 * again at each level shows in it as it shows in time.
 *
 * <p>A ceiling moves down when its shape is made cheaper, and up only with a dated note naming what made it dearer.
 */
class PlanningScaleTest {

    private static final String MODEL = """
            Class desk::Trade { id: Integer[1]; quantity: Float[1]; }
            Class desk::Order { id: Integer[1]; }
            Association desk::OrderTrades { order: desk::Order[0..1]; trades: desk::Trade[*]; }
            ###Relational
            Database store::Desk
            (
                Table TRADE
                (
                    ID INTEGER PRIMARY KEY,
                    ORDER_ID INTEGER,
                    CCY VARCHAR(3),
                    QTY DOUBLE NOT NULL,
                    PRICE DOUBLE NOT NULL
                )
                Table ORDERS (ID INTEGER PRIMARY KEY)
                Join OrderTrades(TRADE.ORDER_ID = ORDERS.ID)
            )
            ###Mapping
            Mapping desk::Mapped
            (
                desk::Trade: Relational { ~mainTable [store::Desk] TRADE
                    id: [store::Desk] TRADE.ID, quantity: [store::Desk] TRADE.QTY }
                desk::Order: Relational { ~mainTable [store::Desk] ORDERS id: [store::Desk] ORDERS.ID }
                desk::OrderTrades: Relational { AssociationMapping (
                    trades: [store::Desk]@OrderTrades, order: [store::Desk]@OrderTrades ) }
            )
            ###Connection
            RelationalDatabaseConnection store::Conn
            {
                type: DuckDB;
                specification: DuckDB { };
                auth: Test;
            }
            ###Runtime
            Runtime test::RT
            {
                mappings: [desk::Mapped];
                connections: [ store::Desk: [ environment: store::Conn ] ];
            }
            """;

    private static final String RUNTIME = "test::RT";

    private static final String TRADE = "|#>{store::Desk.TRADE}#";

    /** A shape: its query at a size, the size it is planned at (and at twice it), and how many times over planning's
     *  allocation and the SQL's length may grow from the one to the other. */
    private record Shape(String name, IntFunction<String> query, int size, double allocation, double sql) {
    }

    private static final List<Shape> SHAPES = List.of(
            new Shape("an if inside an if's then, in a column",
                    n -> TRADE + "->extend(~c: x|" + nested(n) + ")", 100, 3.0, 2.2),
            new Shape("an if inside an if's then, in a filter",
                    n -> TRADE + "->filter(x|" + nested(n) + " > 1.0)", 100, 3.0, 2.2),
            new Shape("an if inside an if's then, under a sum",
                    n -> TRADE + "->groupBy(~[CCY], ~[s: x|" + nested(n) + " : y|$y->sum()])", 100, 3.0, 2.2),
            new Shape("an if inside an if's else",
                    n -> TRADE + "->extend(~c: x|" + ladder(n) + ")", 100, 2.4, 2.2),
            new Shape("a call inside a call",
                    n -> TRADE + "->extend(~c: x|" + "abs(".repeat(n) + "$x.QTY" + ")".repeat(n) + ")", 100, 2.3, 2.2),
            new Shape("terms of one sum",
                    n -> TRADE + "->extend(~c: x|$x.QTY" + " + 1.0".repeat(n) + ")", 100, 2.2, 2.2),
            new Shape("conditions joined by and",
                    n -> TRADE + "->filter(x|" + joined(n, " && ") + ")", 100, 2.5, 2.2),
            new Shape("conditions joined by or",
                    n -> TRADE + "->filter(x|" + joined(n, " || ") + ")", 100, 2.5, 2.2),
            new Shape("filters in a row",
                    n -> TRADE + "->filter(x|$x.QTY > 1.0)".repeat(n), 100, 2.8, 2.2),
            new Shape("columns of one extend",
                    n -> TRADE + "->extend(~[" + columns(n) + "])", 100, 2.2, 2.2),
            new Shape("a path through associations",
                    n -> "|desk::Trade.all()->project(~[v: x|$x" + ".order.trades".repeat(n) + ".id])", 4, 2.8, 3.3),
            // deeper than the lean pass once reached: each level keeps its key and the one value read
            new Shape("a long path through associations",
                    n -> "|desk::Trade.all()->project(~[v: x|$x" + ".order.trades".repeat(n) + ".id])", 16, 3.8, 3.9),
            new Shape("an exists inside an exists", PlanningScaleTest::asked, 16, 3.1, 2.2),
            new Shape("joins in a row", PlanningScaleTest::joins, 64, 3.0, 2.2));

    private static String nested(int n) {
        return "if($x.QTY > 1.0, |".repeat(n) + "$x.PRICE" + ", |0.0)".repeat(n);
    }

    private static String asked(int n) {
        StringBuilder out = new StringBuilder("|desk::Order.all()->filter(o0|");
        for (int i = 0; i < n; i++) {
            out.append("$o").append(i).append(".trades->exists(t").append(i).append("|$t").append(i)
                    .append(".order->exists(o").append(i + 1).append("|");
        }
        return out.append("$o").append(n).append(".id > 1").append("))".repeat(n)).append(")->project(~[id: x|$x.id])")
                .toString();
    }

    private static String joins(int n) {
        StringBuilder out = new StringBuilder(TRADE);
        for (int i = 0; i < n; i++) {
            out.append("->join(#>{store::Desk.TRADE}#->select(~[ID])->rename(~ID, ~t").append(i)
                    .append("), JoinKind.INNER, {a, b|$a.ID == $b.t").append(i).append("})");
        }
        return out.toString();
    }

    private static String ladder(int n) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) {
            out.append("if($x.QTY > ").append(i).append(".0, |").append(i).append(".0, |");
        }
        return out.append("0.0").append(")".repeat(n)).toString();
    }

    private static String joined(int n, String operator) {
        List<String> terms = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            terms.add("($x.QTY > " + i + ".0)");
        }
        return String.join(operator, terms);
    }

    private static String columns(int n) {
        List<String> columns = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            columns.add("c" + i + ": x|$x.QTY + " + i + ".0");
        }
        return String.join(", ", columns);
    }

    @Test
    void planningGrowsAsTheQueryGrows() {
        ModelContext model = Compiler.compileModel(MODEL);
        List<String> over = new ArrayList<>();
        for (Shape shape : SHAPES) {
            TypedQuery once = Compiler.query(model, shape.query().apply(shape.size()));
            TypedQuery twice = Compiler.query(model, shape.query().apply(2 * shape.size()));
            double allocation = (double) allocated(twice) / allocated(once);
            double sql = (double) twice.plan(RUNTIME).sql().length() / once.plan(RUNTIME).sql().length();
            if (allocation > shape.allocation() || sql > shape.sql()) {
                over.add(String.format(Locale.ROOT, "%s, at %d and at %d: planning allocates %.2f times as much (at"
                        + " most %.2f) and its SQL is %.2f times as long (at most %.2f)", shape.name(), shape.size(),
                        2 * shape.size(), allocation, shape.allocation(), sql, shape.sql()));
            }
        }
        assertTrue(over.isEmpty(), "a query twice the size costs more than its ceiling to plan: a walk is made again at"
                + " each level of it, or its SQL repeats what is above it:\n" + String.join("\n", over));
    }

    /** The least this thread allocates planning {@code query}, over three plans after two that settle the JVM. */
    private static long allocated(TypedQuery query) {
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long least = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            long before = threads.getCurrentThreadAllocatedBytes();
            query.plan(RUNTIME);
            long spent = threads.getCurrentThreadAllocatedBytes() - before;
            if (i >= 2) {
                least = Math.min(least, spent);
            }
        }
        return least;
    }
}
