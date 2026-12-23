package com.legend.integration;

import com.legend.error.ModelException;
import com.legend.sql.DialectCapability;
import com.legend.testbackend.StorelessRuntime;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive integration tests for window functions via extend() + over().
 *
 * Uses #TDS inline data — same approach as ExtendCheckerTest and
 * DuckDBIntegrationTest.
 *
 * All patterns are taken directly from proven DuckDBIntegrationTest examples:
 * - Standalone over(): extend(over(~grp), ~col:{p,w,r|$r.field}:y|$y->func())
 * - Chaining over(): extend(~grp->over(~sort->descending()),
 * ~col:{p,w,r|$p->func($r).field})
 * - Frame spec: over(~grp, ~sort->ascending(), unbounded()->rows(unbounded()))
 * - No-window agg: extend(~col:c|$c.field:y|$y->func())
 */
public class ExtendWindowCheckerTest extends AbstractDatabaseTest {

    @BeforeEach
    void setUp() {
        connection = backend().openSession();
        setupDatabase();
    }

    @AfterEach
    void tearDown() {
        if (connection != null)
            connection.close();
    }

    // ==================== Common TDS data ====================

    /** 10-row TDS matching DuckDBIntegrationTest's standard dataset */
    private static final String TDS10 = """
            |#TDS
                id, grp, name
                1, 2, A
                2, 1, B
                3, 3, C
                4, 4, D
                5, 2, E
                6, 1, F
                7, 3, G
                8, 1, H
                9, 5, I
                10, 0, J
            #""";

    /** 5-row TDS with integer partition, order, value */
    private static final String NUMS = """
            |#TDS
                p, o, v
                0, 1, 10
                0, 2, 20
                0, 3, 30
                1, 1, 100
                1, 2, 200
            #""";

    // ==================== Utilities ====================

    private int colIdx(Lean.Result result, String name) {
        for (int i = 0; i < result.columns().size(); i++) {
            if (name.equals(result.columns().get(i).name()))
                return i;
        }
        throw new AssertionError("Column '" + name + "' not found in " +
                result.columns().stream().map(c -> c.name()).toList());
    }

    /** The column {@code name}'s cells as whole numbers, none as null. */
    private List<Integer> ints(Lean.Result result, String name) {
        int i = colIdx(result, name);
        return result.rows().stream().map(row -> row.get(i) == null ? null : ((Number) row.get(i)).intValue()).toList();
    }

    /** The column {@code name}'s cells as doubles, none as null. */
    private List<Double> doubles(Lean.Result result, String name) {
        int i = colIdx(result, name);
        return result.rows().stream().map(row -> row.get(i) == null ? null : ((Number) row.get(i)).doubleValue())
                .toList();
    }

    /** The column {@code name}'s cells as text. */
    private List<String> texts(Lean.Result result, String name) {
        int i = colIdx(result, name);
        return result.rows().stream().map(row -> String.valueOf(row.get(i))).toList();
    }

    /** {@code query} refused by name on the lane's database: a list that holds a reducer's value, however it is
     *  built, read as a list by {@code reader} (the user's rulings of 2026-12-19, "option A", and of 2026-12-20, the
     *  broad rule: {@link ListsOfReducersReadAsAList}). */
    private void refusedAsAList(String query, String reader) {
        ModelException refused = assertThrows(ModelException.class, () -> executeRelation(query), query);
        assertTrue(refused.getMessage().startsWith("a list that holds a reducer's value (")
                && refused.getMessage().contains("), read as a list by " + reader + ", is not supported yet: compute"
                        + " each total in a column of its own first (for example with extend, or a second groupBy),"
                        + " then combine them"), refused.getMessage());
    }

    // ========================================================================
    // 1. Window aggregates — fn1+fn2 with standalone over()
    // Pattern: extend(over(~partition), ~col:{p,w,r|$r.field}:y|$y->func())
    // From DuckDBIntegrationTest line 3475
    // ========================================================================

    @Nested
    @DisplayName("Window aggregates — fn1+fn2 with standalone over()")
    class WindowAggregates {

        @Test
        @DisplayName("sum via plus() — partition by grp")
        void testSum() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~newCol:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // grp=0: id=10 → sum=10; grp=1: id=2+6+8 → sum=16; grp=2: id=1+5 → sum=6
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int newCol = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 0 -> 10;
                    case 1 -> 16;
                    case 2 -> 6;
                    case 3 -> 10;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, newCol, "Sum for grp=" + grp);
            }
        }

        @Test
        @DisplayName("count via size() — partition by grp")
        void testCount() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~cnt:{p,w,r|$r.id}:y|$y->size())");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int cnt = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 0, 4, 5 -> 1;
                    case 2, 3 -> 2;
                    case 1 -> 3;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, cnt, "Count for grp=" + grp);
            }
        }

        @Test
        @DisplayName("max via max() — partition by grp")
        void testMax() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~mx:{p,w,r|$r.id}:y|$y->max())");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int mx = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 0 -> 10;
                    case 1 -> 8;
                    case 2 -> 5;
                    case 3 -> 7;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, mx, "Max for grp=" + grp);
            }
        }

        @Test
        @DisplayName("min via min() — partition by grp")
        void testMin() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~mn:{p,w,r|$r.id}:y|$y->min())");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int mn = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 0 -> 10;
                    case 1 -> 2;
                    case 2 -> 1;
                    case 3 -> 3;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, mn, "Min for grp=" + grp);
            }
        }

        @Test
        @DisplayName("average via average() — partition by grp")
        void testAverage() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~avg:{p,w,r|$r.id}:y|$y->average())");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                double avg = ((Number) row.get(3)).doubleValue();
                // grp=0: 10/1=10.0, grp=1: 16/3≈5.33, grp=2: 6/2=3.0, grp=3: 10/2=5.0, grp=4:
                // 4/1=4.0, grp=5: 9/1=9.0
                double expected = switch (grp) {
                    case 0 -> 10.0;
                    case 1 -> 16.0 / 3;
                    case 2 -> 3.0;
                    case 3 -> 5.0;
                    case 4 -> 4.0;
                    case 5 -> 9.0;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, avg, 0.01, "Avg for grp=" + grp);
            }
        }

        @Test
        @DisplayName("sum with partition+sort — from NUMS")
        void testSumWithPartitionAndSort() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending()), ~total:{p,w,r|$r.v}:y|$y->plus())");
            assertEquals(5, r.rowCount());
            // Running sum: p=0: [10, 30, 60], p=1: [100, 300]
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int o = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                if (p == 0) {
                    int expected = switch (o) {
                        case 1 -> 10;
                        case 2 -> 30;
                        case 3 -> 60;
                        default -> -1;
                    };
                    assertEquals(expected, total, "Running sum p=0,o=" + o);
                } else {
                    int expected = switch (o) {
                        case 1 -> 100;
                        case 2 -> 300;
                        default -> -1;
                    };
                    assertEquals(expected, total, "Running sum p=1,o=" + o);
                }
            }
        }

        @Test
        @DisplayName("joinStrings with partition+sort+frame — exact PCT pattern")
        void testJoinStringsWithFrame() {
            // Exact pattern from
            // DuckDBIntegrationTest.testOLAPAggStringWithPartitionAndOrderASCUnboundedWindow
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending(), unbounded()->rows(unbounded())), ~newCol:{p,w,r|$r.name}:y|$y->joinStrings(''))");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                String newCol = (String) row.get(3);
                String expected = switch (grp) {
                    case 0 -> "J";
                    case 1 -> "BFH";
                    case 2 -> "AE";
                    case 3 -> "CG";
                    case 4 -> "D";
                    case 5 -> "I";
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, newCol, "For grp=" + grp);
            }
        }

        @Test
        @DisplayName("multiple window agg columns — exact PCT pattern")
        void testMultipleWindowAggColumns() {
            // From
            // DuckDBIntegrationTest.testOLAPAggWithPartitionAndOrderUnboundedWindowMultipleColumns
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->descending(), unbounded()->rows(unbounded())), ~[newCol:{p,w,r|$r.name}:y|$y->joinStrings(''),other:{p,w,r|$r.id}:y|$y->plus()])");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                String newCol = (String) row.get(3);
                int other = ((Number) row.get(4)).intValue();
                if (grp == 1) {
                    assertEquals("HFB", newCol);
                    assertEquals(16, other);
                }
            }
        }

        @Test
        @DisplayName("multiple sort columns — exact PCT pattern")
        void testMultipleSortColumns() {
            // From
            // DuckDBIntegrationTest.testOLAPWithPartitionAndMultipleOrderWindowMultipleColumnsWithFilter
            var r = executeRelation(
                    """
                            |#TDS
                                id, grp, name, height
                                1, 2, A, 11
                                2, 1, B, 12
                                3, 3, C, 12
                                4, 3, B, 11
                                5, 2, B, 13
                                6, 1, C, 12
                                7, 3, A, 13
                                8, 1, B, 14
                            #->extend(over(~grp, [~name->ascending(), ~height->ascending()]), ~newCol:{p,w,r|$r.id}:y|$y->plus())""");
            assertEquals(8, r.rowCount());
            // grp=1 (B12=2, B14=8, C12=6 sorted by name asc, height asc): running sums [2,
            // 10, 16]
            // grp=2 (A11=1, B13=5 sorted): running sums [1, 6]
            // grp=3 (A13=7, B11=4, C12=3 sorted): running sums [7, 11, 14]
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int newCol = ((Number) row.get(4)).intValue();
                int expected = switch (id) {
                    case 1 -> 1; // grp=2, A11 first
                    case 2 -> 2; // grp=1, B12 first
                    case 5 -> 6; // grp=2, B13 second: 1+5
                    case 6 -> 16; // grp=1, C12 third: 2+8+6
                    case 7 -> 7; // grp=3, A13 first
                    case 8 -> 10; // grp=1, B14 second: 2+8
                    case 4 -> 11; // grp=3, B11 second: 7+4
                    case 3 -> 14; // grp=3, C12 third: 7+4+3
                    default -> -1;
                };
                assertEquals(expected, newCol, "newCol for id=" + id);
            }
        }

        @Test
        @DisplayName("sum preserves original columns")
        void testSumPreservesColumns() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~total:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(4, r.columns().size());
            assertEquals("id", r.columns().get(0).name());
            assertEquals("grp", r.columns().get(1).name());
            assertEquals("name", r.columns().get(2).name());
            assertEquals("total", r.columns().get(3).name());
        }
    }

    // ========================================================================
    // 2. No-window aggregates — fn1+fn2 without over()
    // Pattern: extend(~col:c|$c.field:y|$y->func())
    // From DuckDBIntegrationTest line 3371
    // ========================================================================

    @Nested
    @DisplayName("No-window aggregates — fn1+fn2 without over()")
    class NoWindowAggregates {

        @Test
        @DisplayName("sum entire relation via plus()")
        void testSumAll() {
            var r = executeRelation(TDS10 +
                    "->extend(~[newCol:c|$c.id:y|$y->plus(), other:c|$c.grp:y|$y->plus()])");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                assertEquals(55, ((Number) row.get(3)).intValue(), "newCol=sum(id)=55");
                assertEquals(22, ((Number) row.get(4)).intValue(), "other=sum(grp)=22");
            }
        }

        @Test
        @DisplayName("average entire relation")
        void testAvgAll() {
            var r = executeRelation(TDS10 +
                    "->extend(~avg:c|$c.id:y|$y->average())");
            for (var row : r.rows()) {
                assertEquals(5.5, ((Number) row.get(3)).doubleValue(), 0.01);
            }
        }

        @Test
        @DisplayName("count entire relation")
        void testCountAll() {
            var r = executeRelation(TDS10 +
                    "->extend(~cnt:c|$c.id:y|$y->size())");
            for (var row : r.rows()) {
                assertEquals(10, ((Number) row.get(3)).intValue());
            }
        }

        @Test
        @DisplayName("min entire relation")
        void testMinAll() {
            var r = executeRelation(TDS10 +
                    "->extend(~mn:c|$c.id:y|$y->min())");
            for (var row : r.rows()) {
                assertEquals(1, ((Number) row.get(3)).intValue());
            }
        }

        @Test
        @DisplayName("max entire relation")
        void testMaxAll() {
            var r = executeRelation(TDS10 +
                    "->extend(~mx:c|$c.id:y|$y->max())");
            for (var row : r.rows()) {
                assertEquals(10, ((Number) row.get(3)).intValue());
            }
        }

        @Test
        @DisplayName("preserves original columns")
        void testPreservesColumns() {
            var r = executeRelation(TDS10 +
                    "->extend(~total:c|$c.id:y|$y->plus())");
            assertEquals(4, r.columns().size());
            assertEquals("total", r.columns().get(3).name());
        }
    }

    // ========================================================================
    // 3. Ranking functions — chaining over()
    // Pattern: extend(~grp->over(~sort->descending()), ~col:{p,w,r|$p->func($r)})
    // 2-param: rowNumber, ntile
    // ========================================================================

    @Nested
    @DisplayName("Ranking window functions")
    class RankingFunctions {

        @Test
        @DisplayName("rowNumber — desc sort")
        void testRowNumber() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "rn".equals(c.name())));
            for (var row : r.rows()) {
                long rn = ((Number) row.get(colIdx(r, "rn"))).longValue();
                assertTrue(rn >= 1, "Row number should be >= 1");
            }
        }

        @Test
        @DisplayName("rowNumber — ascending sort")
        void testRowNumberAsc() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                long rn = ((Number) row.get(colIdx(r, "rn"))).longValue();
                assertTrue(rn >= 1, "Row number should be >= 1");
            }
        }

        @Test
        @DisplayName("ntile(2) — split into 2 buckets")
        void testNtile2() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~bucket:{p,w,r|$p->ntile($r,2)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int bucket = ((Number) row.get(colIdx(r, "bucket"))).intValue();
                assertTrue(bucket == 1 || bucket == 2, "Bucket should be 1 or 2");
            }
        }

        @Test
        @DisplayName("ntile(3)")
        void testNtile3() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~bucket:{p,w,r|$p->ntile($r,3)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int bucket = ((Number) row.get(colIdx(r, "bucket"))).intValue();
                assertTrue(bucket >= 1 && bucket <= 3, "Bucket should be 1, 2, or 3 but was " + bucket);
            }
        }

        @Test
        @DisplayName("rowNumber — single-element partition")
        void testRowNumberSinglePartition() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            // grp=0 (id=10), grp=4 (id=4), grp=5 (id=9) each have 1 row ⇒ rn=1
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                if (grp == 0 || grp == 4 || grp == 5) {
                    assertEquals(1, ((Number) row.get(colIdx(r, "rn"))).intValue(),
                            "Single-element partition grp=" + grp + " should have rn=1");
                }
            }
        }

        @Test
        @DisplayName("rowNumber preserves all columns")
        void testRowNumberPreservesColumns() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(4, r.columns().size());
            assertEquals("rn", r.columns().get(3).name());
        }

        @Test
        @DisplayName("rowNumber on NUMS")
        void testRowNumberNums() {
            var r = executeRelation(NUMS +
                    "->extend(~p->over(~o->ascending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(5, r.rowCount());
            // p=0 has 3 rows → rn 1,2,3; p=1 has 2 rows → rn 1,2
            for (var row : r.rows()) {
                int o = ((Number) row.get(1)).intValue();
                int rn = ((Number) row.get(colIdx(r, "rn"))).intValue();
                assertEquals(o, rn, "Row number should match order column");
            }
        }
    }

    // ========================================================================
    // 4. Offset/value window functions — chaining over()
    // Pattern: extend(~grp->over(~sort->descending()), ~col:{p,w,r|$p->func($r).field})
    // From DuckDBIntegrationTest lines 3787, 5313
    // ========================================================================

    @Nested
    @DisplayName("Offset window functions")
    class OffsetFunctions {

        @Test
        @DisplayName("nth value — 2nd row by id desc")
        void testNth() {
            // Exact pattern from DuckDBIntegrationTest.testNthValueWindowFunction
            var r = executeRelation("""
                    |#TDS
                        id, grp, name
                        1, 2, A
                        2, 1, B
                        3, 3, C
                        4, 4, D
                        5, 2, E
                    #->extend(~grp->over(~id->descending()), ~newCol:{p,w,r|$p->nth($w, $r, 2).id})""");
            assertEquals(5, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "newCol".equals(c.name())));
        }

        @Test
        @DisplayName("lead — next row's id")
        void testLead() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~next:{p,w,r|$p->lead($r).id})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "next".equals(c.name())));
        }

        @Test
        @DisplayName("lag — previous row's id")
        void testLag() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~prev:{p,w,r|$p->lag($r).id})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "prev".equals(c.name())));
        }

        @Test
        @DisplayName("lead returns null for last row in partition")
        void testLeadLastRow() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~next:{p,w,r|$p->lead($r).id})");
            // At least some rows should have null lead (last in partition)
            boolean foundNull = r.rows().stream()
                    .anyMatch(row -> row.get(colIdx(r, "next")) == null);
            assertTrue(foundNull, "Last row in each partition should have null lead");
        }

        @Test
        @DisplayName("lag returns null for first row in partition")
        void testLagFirstRow() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~prev:{p,w,r|$p->lag($r).id})");
            boolean foundNull = r.rows().stream()
                    .anyMatch(row -> row.get(colIdx(r, "prev")) == null);
            assertTrue(foundNull, "First row in each partition should have null lag");
        }

        @Test
        @DisplayName("first value with window")
        void testFirst() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~fst:{p,w,r|$p->first($w,$r).name})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "fst".equals(c.name())));
        }

        @Test
        @DisplayName("nth on NUMS dataset")
        void testNthNums() {
            var r = executeRelation(NUMS +
                    "->extend(~p->over(~o->ascending()), ~nth:{p,w,r|$p->nth($w, $r, 1).v})");
            assertEquals(5, r.rowCount());
            // nth(1) returns the 1st row's v in the window frame
            // p=0 (o=1,2,3): nth(1)=10 for all; p=1 (o=1,2): nth(1)=100 for all
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int nth = ((Number) row.get(3)).intValue();
                if (p == 0)
                    assertEquals(10, nth, "nth(1) for p=0 should be first value");
                else
                    assertEquals(100, nth, "nth(1) for p=1 should be first value");
            }
        }
    }

    // ========================================================================
    // 5. Over clause variants
    // ========================================================================

    @Nested
    @DisplayName("Over clause variants")
    class OverClauseVariants {

        @Test
        @DisplayName("standalone over — partition only")
        void testPartitionOnly() {
            // From DuckDBIntegrationTest line 3475
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~total:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // grp=1: sum(2,6,8)=16, grp=2: sum(1,5)=6
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                if (grp == 1)
                    assertEquals(16, total);
                if (grp == 2)
                    assertEquals(6, total);
            }
        }

        @Test
        @DisplayName("standalone over — partition + sort")
        void testPartitionAndSort() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~total:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // Running sum within partition: grp=1 (ids 2,6,8 asc): [2, 8, 16]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals(2, ((Number) grp1Rows.get(0).get(3)).intValue());
            assertEquals(8, ((Number) grp1Rows.get(1).get(3)).intValue());
            assertEquals(16, ((Number) grp1Rows.get(2).get(3)).intValue());
        }

        @Test
        @DisplayName("standalone over — partition + sort + frame")
        void testPartitionSortFrame() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending(), unbounded()->rows(unbounded())), ~total:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // Unbounded frame = full partition sum: grp=1 sum=16, grp=2 sum=6
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                if (grp == 1)
                    assertEquals(16, total);
                if (grp == 2)
                    assertEquals(6, total);
            }
        }

        @Test
        @DisplayName("chaining over — partition + sort for ranking")
        void testChainingPartAndSort() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(10, r.rowCount());
            // Each partition gets row numbers 1..N descending by id
            for (var row : r.rows()) {
                long rn = ((Number) row.get(colIdx(r, "rn"))).longValue();
                assertTrue(rn >= 1, "Row number should be >= 1");
            }
        }

        @Test
        @DisplayName("chaining over — no sort for aggregate")
        void testChainingPartOnly() {
            // From DuckDBIntegrationTest line 4546
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(), ~newCol:{p,w,r|$r.id}:y|$y->size())");
            assertEquals(10, r.rowCount());
            // grp=1 has 3 rows
            var grp1Row = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .findFirst().orElseThrow();
            assertEquals(3, ((Number) grp1Row.get(3)).intValue());
        }

        @Test
        @DisplayName("extend in pipeline: filter → window")
        void testFilterThenWindow() {
            var r = executeRelation(TDS10 +
                    "->filter(x | $x.grp > 2)" +
                    "->extend(over(~grp), ~total:{p,w,r|$r.id}:y|$y->plus())");
            // grp>2: grp=3(ids 3,7), grp=4(id 4), grp=5(id 9) → 4 rows
            assertEquals(4, r.rowCount());
            // grp=3: sum(3,7)=10, grp=4: sum(4)=4, grp=5: sum(9)=9
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 3 -> 10;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> -1;
                };
                assertEquals(expected, total, "total for grp=" + grp);
            }
        }

        @Test
        @DisplayName("extend in pipeline: window → filter")
        void testWindowThenFilter() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})" +
                    "->filter(x | $x.rn == 1)");
            // 6 partitions → 6 rows with rn=1
            assertEquals(6, r.rowCount());
            for (var row : r.rows()) {
                assertEquals(1, ((Number) row.get(colIdx(r, "rn"))).intValue());
            }
        }

        @Test
        @DisplayName("extend in pipeline: window → sort")
        void testWindowThenSort() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})" +
                    "->sort(ascending(~rn))");
            assertEquals(10, r.rowCount());
            // After sort by rn ascending, first rows should have rn=1
            int firstRn = ((Number) r.rows().get(0).get(colIdx(r, "rn"))).intValue();
            assertEquals(1, firstRn, "First row after sort should have rn=1");
        }
    }

    // ========================================================================
    // 6. Frame specifications
    // Frame constructor: unbounded()->rows(N) or N->rows(M)
    // From DuckDBIntegrationTest line 3587
    // ========================================================================

    @Nested
    @DisplayName("Frame specifications")
    class FrameSpecs {

        @Test
        @DisplayName("unbounded frame — entire partition")
        void testUnboundedFrame() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(unbounded())), ~total:{p,w,r|$r.v}:y|$y->plus())");
            assertEquals(5, r.rowCount());
            // Every row in partition 0 should have sum=60, partition 1 sum=300
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int total = ((Number) row.get(3)).intValue();
                if (p == 0)
                    assertEquals(60, total);
                else
                    assertEquals(300, total);
            }
        }

        @Test
        @DisplayName("running sum — unbounded to current")
        void testRunningSumFrame() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)), ~rs:{p,w,r|$r.v}:y|$y->plus())");
            assertEquals(5, r.rowCount());
            // Running sum: p=0: [10, 30, 60], p=1: [100, 300]
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int o = ((Number) row.get(1)).intValue();
                int rs = ((Number) row.get(3)).intValue();
                if (p == 0) {
                    int expected = switch (o) {
                        case 1 -> 10;
                        case 2 -> 30;
                        case 3 -> 60;
                        default -> -1;
                    };
                    assertEquals(expected, rs, "Running sum p=0,o=" + o);
                } else {
                    int expected = switch (o) {
                        case 1 -> 100;
                        case 2 -> 300;
                        default -> -1;
                    };
                    assertEquals(expected, rs, "Running sum p=1,o=" + o);
                }
            }
        }

        @Test
        @DisplayName("sliding window — previous 1 to next 1")
        void testSlidingFrame() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), (-1)->rows(1)), ~avg3:{p,w,r|$r.v}:y|$y->average())");
            assertEquals(5, r.rowCount());
            // Sliding avg (-1,+1): p=0: o=1→avg(10,20)=15, o=2→avg(10,20,30)=20,
            // o=3→avg(20,30)=25
            // p=1: o=1→avg(100,200)=150, o=2→avg(100,200)=150
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int o = ((Number) row.get(1)).intValue();
                double avg3 = ((Number) row.get(3)).doubleValue();
                if (p == 0 && o == 2)
                    assertEquals(20.0, avg3, 0.01, "Middle of p=0");
                if (p == 1)
                    assertEquals(150.0, avg3, 0.01, "p=1,o=" + o);
            }
        }

        @Test
        @DisplayName("current row only — 0 to 0")
        void testCurrentRowFrame() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), 0->rows(0)), ~cur:{p,w,r|$r.v}:y|$y->plus())");
            // sum of just current row = current value
            for (var row : r.rows()) {
                int v = ((Number) row.get(2)).intValue();
                int cur = ((Number) row.get(3)).intValue();
                assertEquals(v, cur, "Current row frame sum should equal value itself");
            }
        }

        @Test
        @DisplayName("running min — unbounded to current")
        void testRunningMin() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)), ~runMin:{p,w,r|$r.v}:y|$y->min())");
            // Running min in each partition should be the first value (ascending order)
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int runMin = ((Number) row.get(3)).intValue();
                if (p == 0)
                    assertEquals(10, runMin);
                else
                    assertEquals(100, runMin);
            }
        }

        @Test
        @DisplayName("running max — unbounded to current")
        void testRunningMax() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)), ~runMax:{p,w,r|$r.v}:y|$y->max())");
            assertEquals(5, r.rowCount());
            // Running max: p=0: [10, 20, 30], p=1: [100, 200]
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int o = ((Number) row.get(1)).intValue();
                int runMax = ((Number) row.get(3)).intValue();
                if (p == 0)
                    assertEquals(o * 10, runMax, "Running max p=0,o=" + o);
                else
                    assertEquals(o * 100, runMax, "Running max p=1,o=" + o);
            }
        }

        @Test
        @DisplayName("running count — unbounded to current")
        void testRunningCount() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)), ~cnt:{p,w,r|$r.v}:y|$y->size())");
            assertEquals(5, r.rowCount());
            // Running count: p=0: [1, 2, 3], p=1: [1, 2]
            for (var row : r.rows()) {
                int o = ((Number) row.get(1)).intValue();
                int cnt = ((Number) row.get(3)).intValue();
                assertEquals(o, cnt, "Running count should match order column");
            }
        }

        @Test
        @DisplayName("unbounded frame with TDS10")
        void testUnboundedFrameTDS10() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending(), unbounded()->rows(unbounded())), ~total:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                if (grp == 1)
                    assertEquals(16, total, "grp=1 total should be 16");
            }
        }

        @Test
        @DisplayName("running sum with TDS10")
        void testRunningSumTDS10() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending(), unbounded()->rows(0)), ~rs:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // Spot-check grp=1 (ids 2,6,8 ascending): running sums [2, 8, 16]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals(3, grp1Rows.size());
            assertEquals(2, ((Number) grp1Rows.get(0).get(3)).intValue());
            assertEquals(8, ((Number) grp1Rows.get(1).get(3)).intValue());
            assertEquals(16, ((Number) grp1Rows.get(2).get(3)).intValue());
        }
    }

    // ========================================================================
    // 8. Additional ranking functions — rank, denseRank, percentRank, cumeDist
    // ========================================================================

    @Nested
    @DisplayName("Additional ranking functions")
    class AdditionalRankingFunctions {

        @Test
        @DisplayName("rank — partition by grp, order by id desc")
        void testRank() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rnk:{p,w,r|$p->rank($w,$r)})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "rnk".equals(c.name())));
            for (var row : r.rows()) {
                long rnk = ((Number) row.get(colIdx(r, "rnk"))).longValue();
                assertTrue(rnk >= 1, "Rank should be >= 1");
            }
        }

        @Test
        @DisplayName("denseRank — partition by grp, order by id desc")
        void testDenseRank() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~drnk:{p,w,r|$p->denseRank($w,$r)})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "drnk".equals(c.name())));
            for (var row : r.rows()) {
                long drnk = ((Number) row.get(colIdx(r, "drnk"))).longValue();
                assertTrue(drnk >= 1, "Dense rank should be >= 1");
            }
        }

        @Test
        @DisplayName("percentRank — partition by grp, order by id desc")
        void testPercentRank() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~prnk:{p,w,r|$p->percentRank($w,$r)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                double prnk = ((Number) row.get(colIdx(r, "prnk"))).doubleValue();
                assertTrue(prnk >= 0 && prnk <= 1, "Percent rank should be between 0 and 1");
            }
        }

        @Test
        @DisplayName("cumulativeDistribution — partition by grp, order by id desc")
        void testCumeDist() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~cdist:{p,w,r|$p->cumulativeDistribution($w,$r)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                double cdist = ((Number) row.get(colIdx(r, "cdist"))).doubleValue();
                assertTrue(cdist > 0 && cdist <= 1, "Cumulative distribution should be > 0 and <= 1");
            }
        }

        @Test
        @DisplayName("rank on ascending sort")
        void testRankAsc() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~rnk:{p,w,r|$p->rank($w,$r)})");
            assertEquals(10, r.rowCount());
            for (var row : r.rows()) {
                long rnk = ((Number) row.get(colIdx(r, "rnk"))).longValue();
                assertTrue(rnk >= 1, "Rank should be >= 1");
            }
        }

        @Test
        @DisplayName("denseRank on ascending sort on NUMS")
        void testDenseRankNums() {
            var r = executeRelation(NUMS +
                    "->extend(~p->over(~o->ascending()), ~drnk:{p,w,r|$p->denseRank($w,$r)})");
            assertEquals(5, r.rowCount());
            // Each o value is unique within partition, so dense rank = row position
            for (var row : r.rows()) {
                int o = ((Number) row.get(1)).intValue();
                int drnk = ((Number) row.get(colIdx(r, "drnk"))).intValue();
                assertEquals(o, drnk, "Dense rank should match order column");
            }
        }

        @Test
        @DisplayName("rank preserves columns")
        void testRankPreservesColumns() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rnk:{p,w,r|$p->rank($w,$r)})");
            assertEquals(4, r.columns().size());
            assertEquals("rnk", r.columns().get(3).name());
        }
    }

    // ========================================================================
    // 9. Additional offset functions — last()
    // ========================================================================

    @Nested
    @DisplayName("Additional offset functions")
    class AdditionalOffsetFunctions {

        @Test
        @DisplayName("last value with window")
        void testLast() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~lst:{p,w,r|$p->last($w,$r).name})");
            assertEquals(10, r.rowCount());
            assertTrue(r.columns().stream().anyMatch(c -> "lst".equals(c.name())));
        }

        @Test
        @DisplayName("last on NUMS dataset")
        void testLastNums() {
            var r = executeRelation(NUMS +
                    "->extend(~p->over(~o->ascending()), ~lst:{p,w,r|$p->last($w,$r).v})");
            assertEquals(5, r.rowCount());
            // last() with ascending order returns the last row's v in the window
            for (var row : r.rows()) {
                int lst = ((Number) row.get(3)).intValue();
                // Default frame (unbounded preceding to current): last = current row value
                int v = ((Number) row.get(2)).intValue();
                assertEquals(v, lst, "last() with default frame should be current row's v");
            }
        }

        @Test
        @DisplayName("first and last in same extend via array")
        void testFirstAndLastArray() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~[fst:{p,w,r|$p->first($w,$r).name}, lst:{p,w,r|$p->last($w,$r).name}])");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
        }
    }

    // ========================================================================
    // 10. Window aggregates — order-only (no partition)
    // ========================================================================

    @Nested
    @DisplayName("Window agg — order-only (no partition)")
    class OrderOnlyWindowAgg {

        @Test
        @DisplayName("running sum via plus() — order by id ascending")
        void testRunningSumOrderOnly() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~id->ascending()), ~runSum:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // No partition → running sum over all rows ordered by id ascending
            // id=1: sum=1, id=2: sum=3, ..., id=N: sum=N*(N+1)/2
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int runSum = ((Number) row.get(3)).intValue();
                assertEquals(id * (id + 1) / 2, runSum, "Running sum at id=" + id);
            }
        }

        @Test
        @DisplayName("running sum via plus() — order by id descending")
        void testRunningSumOrderDesc() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~id->descending()), ~runSum:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // Descending: id=10 first (sum=10), then id=9 (sum=19), ... id=1 (sum=55)
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int runSum = ((Number) row.get(3)).intValue();
                // sum of ids from 10 down to id = 55 - id*(id-1)/2
                assertEquals(55 - id * (id - 1) / 2, runSum, "Running sum desc at id=" + id);
            }
        }

        @Test
        @DisplayName("running count via size() — order by id ascending")
        void testRunningCountOrderOnly() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~id->ascending()), ~cnt:{p,w,r|$r.id}:y|$y->size())");
            assertEquals(10, r.rowCount());
            // Running count ascending: at id=N, count should be N
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int cnt = ((Number) row.get(3)).intValue();
                assertEquals(id, cnt, "Running count at id=" + id);
            }
        }
    }

    // ========================================================================
    // 11. Window aggregates — running aggregates (partition+sort, default frame)
    // ========================================================================

    @Nested
    @DisplayName("Window agg — running aggregates with partition+sort")
    class RunningAggregates {

        @Test
        @DisplayName("running sum — partition by grp, sort by id asc")
        void testRunningSum() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~runSum:{p,w,r|$r.id}:y|$y->plus())");
            assertEquals(10, r.rowCount());
            // Spot-check grp=1 (ids 2,6,8 asc): running sums [2, 8, 16]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals(2, ((Number) grp1Rows.get(0).get(3)).intValue());
            assertEquals(8, ((Number) grp1Rows.get(1).get(3)).intValue());
            assertEquals(16, ((Number) grp1Rows.get(2).get(3)).intValue());
        }

        @Test
        @DisplayName("running count — partition by grp, sort by id asc")
        void testRunningCount() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~runCnt:{p,w,r|$r.id}:y|$y->size())");
            assertEquals(10, r.rowCount());
            // Spot-check grp=1 (ids 2,6,8): running counts [1, 2, 3]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals(1, ((Number) grp1Rows.get(0).get(3)).intValue());
            assertEquals(2, ((Number) grp1Rows.get(1).get(3)).intValue());
            assertEquals(3, ((Number) grp1Rows.get(2).get(3)).intValue());
        }

        @Test
        @DisplayName("running min — partition by grp, sort by id asc")
        void testRunningMin() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~runMin:{p,w,r|$r.id}:y|$y->min())");
            assertEquals(10, r.rowCount());
            // Running min within each partition is always the first (smallest) id
            // grp=0: min=10, grp=1: min=2, grp=2: min=1, grp=3: min=3, grp=4: min=4, grp=5:
            // min=9
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int runMin = ((Number) row.get(3)).intValue();
                int expected = switch (grp) {
                    case 0 -> 10;
                    case 1 -> 2;
                    case 2 -> 1;
                    case 3 -> 3;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> throw new AssertionError("Unexpected grp: " + grp);
                };
                assertEquals(expected, runMin, "Running min for grp=" + grp);
            }
        }

        @Test
        @DisplayName("running max — partition by grp, sort by id asc")
        void testRunningMax() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~runMax:{p,w,r|$r.id}:y|$y->max())");
            assertEquals(10, r.rowCount());
            // Running max = current id (since sorted ascending, max is always the current
            // row)
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int runMax = ((Number) row.get(3)).intValue();
                assertEquals(id, runMax, "Running max should be current id");
            }
        }

        @Test
        @DisplayName("running average — partition by grp, sort by id asc")
        void testRunningAvg() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~runAvg:{p,w,r|$r.id}:y|$y->average())");
            assertEquals(10, r.rowCount());
            // Spot-check grp=1 (ids 2,6,8): running avg [2.0, 4.0, 5.33..]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals(2.0, ((Number) grp1Rows.get(0).get(3)).doubleValue(), 0.01);
            assertEquals(4.0, ((Number) grp1Rows.get(1).get(3)).doubleValue(), 0.01);
            assertEquals(16.0 / 3, ((Number) grp1Rows.get(2).get(3)).doubleValue(), 0.01);
        }

        @Test
        @DisplayName("running joinStrings — partition by grp, sort by id asc")
        void testRunningJoinStrings() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->ascending()), ~names:{p,w,r|$r.name}:y|$y->joinStrings(''))");
            assertEquals(10, r.rowCount());
            // Spot-check grp=1 (names B,F,H sorted by id 2,6,8): running ["B", "BF", "BFH"]
            var grp1Rows = r.rows().stream()
                    .filter(row -> ((Number) row.get(1)).intValue() == 1)
                    .sorted((a, b) -> Integer.compare(((Number) a.get(0)).intValue(), ((Number) b.get(0)).intValue()))
                    .toList();
            assertEquals("B", grp1Rows.get(0).get(3));
            assertEquals("BF", grp1Rows.get(1).get(3));
            assertEquals("BFH", grp1Rows.get(2).get(3));
        }
    }

    // ========================================================================
    // 12. Multiple partition columns
    // ========================================================================

    @Nested
    @DisplayName("Multiple partition columns")
    class MultiplePartitionColumns {

        @Test
        @DisplayName("over with two partition columns — aggregate")
        void testTwoPartitionColumnsAgg() {
            var r = executeRelation("""
                    |#TDS
                        id, grp, grp2, name
                        1, 2, 2, A
                        2, 1, 1, B
                        3, 3, 3, C
                        4, 4, 4, D
                        5, 2, 2, E
                        6, 1, 2, F
                        7, 3, 3, G
                        8, 1, 1, H
                        9, 5, 5, I
                        10, 0, 0, J
                    #->extend(over(~[grp,grp2]), ~total:{p,w,r|$r.id}:y|$y->plus())""");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
        }

        @Test
        @DisplayName("over with two partition columns + sort — ranking")
        void testTwoPartitionColumnsRanking() {
            var r = executeRelation(
                    """
                            |#TDS
                                id, grp, grp2, name
                                1, 2, 2, A
                                2, 1, 1, B
                                3, 3, 3, C
                                4, 4, 4, D
                                5, 2, 2, E
                                6, 1, 2, F
                                7, 3, 3, G
                                8, 1, 1, H
                                9, 5, 5, I
                                10, 0, 0, J
                            #->extend(over(~[grp,grp2], ~id->descending()), ~[newCol:{p,w,r|$p->lead($r).id}, other:{p,w,r|$p->first($w,$r).name}])""");
            assertEquals(10, r.rowCount());
            assertEquals(6, r.columns().size());
        }

        @Test
        @DisplayName("over with two partition columns + sort — row number")
        void testTwoPartitionColumnsRowNumber() {
            var r = executeRelation("""
                    |#TDS
                        id, grp, grp2
                        1, 1, 1
                        2, 1, 1
                        3, 1, 2
                        4, 2, 1
                    #->extend(over(~[grp,grp2], ~id->ascending()), ~rn:{p,w,r|$p->rowNumber($r)})""");
            assertEquals(4, r.rowCount());
            // (grp=1,grp2=1): ids 1,2 → rn 1,2; (grp=1,grp2=2): id 3 → rn 1;
            // (grp=2,grp2=1): id 4 → rn 1
            for (var row : r.rows()) {
                int id = ((Number) row.get(0)).intValue();
                int rn = ((Number) row.get(colIdx(r, "rn"))).intValue();
                int expected = switch (id) {
                    case 1 -> 1;
                    case 2 -> 2;
                    case 3 -> 1;
                    case 4 -> 1;
                    default -> -1;
                };
                assertEquals(expected, rn, "rn for id=" + id);
            }
        }
    }

    // ========================================================================
    // 13. Multiple window agg columns with mixed aggregation functions
    // ========================================================================

    @Nested
    @DisplayName("Mixed window aggregate columns")
    class MixedWindowAggColumns {

        @Test
        @DisplayName("sum and count together — partition only")
        void testSumAndCount() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~[total:{p,w,r|$r.id}:y|$y->plus(), cnt:{p,w,r|$r.id}:y|$y->size()])");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                int total = ((Number) row.get(3)).intValue();
                int cnt = ((Number) row.get(4)).intValue();
                if (grp == 1) {
                    assertEquals(16, total);
                    assertEquals(3, cnt);
                }
            }
        }

        @Test
        @DisplayName("min and max together — partition only")
        void testMinAndMax() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~[mn:{p,w,r|$r.id}:y|$y->min(), mx:{p,w,r|$r.id}:y|$y->max()])");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                if (grp == 1) {
                    assertEquals(2, ((Number) row.get(3)).intValue());
                    assertEquals(8, ((Number) row.get(4)).intValue());
                }
            }
        }

        @Test
        @DisplayName("sum and average together — partition+sort+frame")
        void testSumAndAvgWithFrame() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p, ~o->ascending(), unbounded()->rows(unbounded())), " +
                    "~[total:{p,w,r|$r.v}:y|$y->plus(), avg:{p,w,r|$r.v}:y|$y->average()])");
            assertEquals(5, r.rowCount());
            assertEquals(5, r.columns().size());
            // Unbounded frame: p=0 total=60, avg=20.0; p=1 total=300, avg=150.0
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                int total = ((Number) row.get(3)).intValue();
                double avg = ((Number) row.get(4)).doubleValue();
                if (p == 0) {
                    assertEquals(60, total);
                    assertEquals(20.0, avg, 0.01);
                } else {
                    assertEquals(300, total);
                    assertEquals(150.0, avg, 0.01);
                }
            }
        }

        @Test
        @DisplayName("joinStrings and plus together — partition+sort")
        void testJoinStringsAndPlus() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp, ~id->descending()), ~[names:{p,w,r|$r.name}:y|$y->joinStrings(''), total:{p,w,r|$r.id}:y|$y->plus()])");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
        }
    }

    // ========================================================================
    // 14. Multi-window pipeline — multiple window extends in sequence
    // ========================================================================

    @Nested
    @DisplayName("Multi-window pipelines")
    class MultiWindowPipelines {

        @Test
        @DisplayName("window agg → window ranking")
        void testAggThenRanking() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~total:{p,w,r|$r.id}:y|$y->plus())" +
                    "->extend(~grp->over(~total->descending()), ~rn:{p,w,r|$p->rowNumber($r)})");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            // All rows in same partition have same total, so rn just orders by total desc
            for (var row : r.rows()) {
                long rn = ((Number) row.get(colIdx(r, "rn"))).longValue();
                assertTrue(rn >= 1, "rn should be >= 1");
            }
        }

        @Test
        @DisplayName("window ranking → no-window agg")
        void testRankingThenNoWindowAgg() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})" +
                    "->extend(~maxRn:c|$c.rn:y|$y->max())");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            // maxRn should be 3 (grp=1 has 3 rows so max rn=3)
            for (var row : r.rows()) {
                assertEquals(3, ((Number) row.get(4)).intValue(), "maxRn should be 3");
            }
        }

        @Test
        @DisplayName("window agg → scalar extend → filter")
        void testWindowAggThenScalarThenFilter() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~partSum:{p,w,r|$r.id}:y|$y->plus())" +
                    "->extend(~pct: x | $x.id * 100 / $x.partSum)" +
                    // a division is a Float, compared with a Float (B3 step 5, the one equality)
                    "->filter(x | $x.pct > 40.0)");
            assertTrue(r.rowCount() > 0);
            assertEquals(5, r.columns().size());
        }

        @Test
        @DisplayName("two different window aggs in sequence")
        void testTwoWindowAggs() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~partSum:{p,w,r|$r.id}:y|$y->plus())" +
                    "->extend(over(~grp), ~partCnt:{p,w,r|$r.id}:y|$y->size())");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
            // Spot-check grp=1: partSum=16, partCnt=3
            for (var row : r.rows()) {
                int grp = ((Number) row.get(1)).intValue();
                if (grp == 1) {
                    assertEquals(16, ((Number) row.get(3)).intValue());
                    assertEquals(3, ((Number) row.get(4)).intValue());
                }
            }
        }

        @Test
        @DisplayName("window ranking → filter → groupBy")
        void testRankingFilterGroupBy() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->descending()), ~rn:{p,w,r|$p->rowNumber($r)})" +
                    "->filter(x | $x.rn == 1)" +
                    "->groupBy(~grp, ~topId:x|$x.id:y|$y->plus())");
            assertEquals(6, r.rowCount()); // 6 distinct groups
            // Each group's top row (rn=1, descending id) is the max id in that group
            for (var row : r.rows()) {
                int grp = ((Number) row.get(0)).intValue();
                int topId = ((Number) row.get(1)).intValue();
                int expected = switch (grp) {
                    case 0 -> 10;
                    case 1 -> 8;
                    case 2 -> 5;
                    case 3 -> 7;
                    case 4 -> 4;
                    case 5 -> 9;
                    default -> -1;
                };
                assertEquals(expected, topId, "topId for grp=" + grp);
            }
        }

        @Test
        @DisplayName("window lead → lag in sequence")
        void testLeadThenLag() {
            var r = executeRelation(TDS10 +
                    "->extend(~grp->over(~id->ascending()), ~next:{p,w,r|$p->lead($r).id})" +
                    "->extend(~grp->over(~id->ascending()), ~prev:{p,w,r|$p->lag($r).id})");
            assertEquals(10, r.rowCount());
            assertEquals(5, r.columns().size());
        }

        @Test
        @DisplayName("window extend → sort → slice")
        void testWindowSortSlice() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~partSum:{p,w,r|$r.id}:y|$y->plus())" +
                    "->sort(descending(~partSum))" +
                    "->slice(0, 5)");
            assertEquals(5, r.rowCount());
            // After sort desc by partSum, first row should have highest partSum
            int first = ((Number) r.rows().get(0).get(colIdx(r, "partSum"))).intValue();
            int last = ((Number) r.rows().get(4).get(colIdx(r, "partSum"))).intValue();
            assertTrue(first >= last, "Results should be sorted descending by partSum");
        }

        @Test
        @DisplayName("window extend → select projection")
        void testWindowThenSelect() {
            var r = executeRelation(TDS10 +
                    "->extend(over(~grp), ~total:{p,w,r|$r.id}:y|$y->plus())" +
                    "->select(~[grp, total])");
            assertEquals(10, r.rowCount());
            assertEquals(2, r.columns().size());
        }
    }

    // ========================================================================
    // 14. Statistical aggregate functions — mean, median, mode, stdDev*, variance*,
    // percentile*
    // ========================================================================

    @Nested
    @DisplayName("Statistical aggregates in extend")
    class StatisticalAggregates {

        @Test
        @DisplayName("mean — alias for average (no-window)")
        void testMean() {
            var r = executeRelation(NUMS +
                    "->extend(~m:c|$c.v:y|$y->mean())");
            assertEquals(5, r.rowCount());
            // mean of all values: (10+20+30+100+200)/5 = 72.0
            assertEquals(72.0, ((Number) r.rows().get(0).get(colIdx(r, "m"))).doubleValue(), 0.01);
        }

        @Test
        @DisplayName("mean — windowed with partition")
        void testMeanWindowed() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p), ~m:{p,w,r|$r.v}:y|$y->mean())");
            assertEquals(5, r.rowCount());
            // p=0: mean(10,20,30)=20.0, p=1: mean(100,200)=150.0
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                double m = ((Number) row.get(3)).doubleValue();
                if (p == 0)
                    assertEquals(20.0, m, 0.01);
                else
                    assertEquals(150.0, m, 0.01);
            }
        }

        @Test
        @DisplayName("median — no-window")
        void testMedian() {
            var r = executeRelation(NUMS +
                    "->extend(~med:c|$c.v:y|$y->median())");
            assertEquals(5, r.rowCount());
            // Median of [10,20,30,100,200] = 30 (middle value)
            double med = ((Number) r.rows().get(0).get(colIdx(r, "med"))).doubleValue();
            assertEquals(30.0, med, 0.01);
        }

        @Test
        @DisplayName("median — windowed with partition")
        void testMedianWindowed() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p), ~med:{p,w,r|$r.v}:y|$y->median())");
            assertEquals(5, r.rowCount());
            // p=0: median(10,20,30)=20, p=1: median(100,200)=150
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                double med = ((Number) row.get(3)).doubleValue();
                if (p == 0)
                    assertEquals(20.0, med, 0.01);
                else
                    assertEquals(150.0, med, 0.01);
            }
        }

        @Test
        @DisplayName("mode — no-window")
        void testMode() {
            var r = executeRelation("""
                    |#TDS
                        id, val
                        1, 10
                        2, 20
                        3, 10
                        4, 30
                        5, 10
                    #->extend(~md:c|$c.val:y|$y->mode())""");
            assertEquals(5, r.rowCount());
            // Mode of [10,20,10,30,10] = 10
            assertEquals(10, ((Number) r.rows().get(0).get(colIdx(r, "md"))).intValue());
        }

        @Test
        @DisplayName("stdDevSample — no-window")
        void testStdDevSample() {
            var r = executeRelation(NUMS +
                    "->extend(~sd:c|$c.v:y|$y->stdDevSample())");
            assertEquals(5, r.rowCount());
            double sd = ((Number) r.rows().get(0).get(colIdx(r, "sd"))).doubleValue();
            // stddev_samp([10,20,30,100,200]) ≈ 79.81 (mean=72, sum_sq_dev=25480, /4=6370)
            assertEquals(79.81, sd, 0.1);
        }

        @Test
        @DisplayName("stdDevPopulation — no-window")
        void testStdDevPopulation() {
            var r = executeRelation(NUMS +
                    "->extend(~sd:c|$c.v:y|$y->stdDevPopulation())");
            assertEquals(5, r.rowCount());
            double sd = ((Number) r.rows().get(0).get(colIdx(r, "sd"))).doubleValue();
            // stddev_pop([10,20,30,100,200]) ≈ 71.39 (mean=72, sum_sq_dev=25480, /5=5096)
            assertEquals(71.39, sd, 0.1);
        }

        @Test
        @DisplayName("varianceSample — no-window")
        void testVarianceSample() {
            var r = executeRelation(NUMS +
                    "->extend(~vr:c|$c.v:y|$y->varianceSample())");
            assertEquals(5, r.rowCount());
            double vr = ((Number) r.rows().get(0).get(colIdx(r, "vr"))).doubleValue();
            // var_samp([10,20,30,100,200]) = 6370.0 (sum_sq_dev=25480 / (5-1))
            assertEquals(6370.0, vr, 1.0);
        }

        @Test
        @DisplayName("variancePopulation — no-window")
        void testVariancePopulation() {
            var r = executeRelation(NUMS +
                    "->extend(~vr:c|$c.v:y|$y->variancePopulation())");
            assertEquals(5, r.rowCount());
            double vr = ((Number) r.rows().get(0).get(colIdx(r, "vr"))).doubleValue();
            // var_pop([10,20,30,100,200]) = 5096.0 (sum_sq_dev=25480 / 5)
            assertEquals(5096.0, vr, 1.0);
        }

        @Test
        @DisplayName("percentile — 50th percentile (no-window)")
        void testPercentile() {
            var r = executeRelation(NUMS +
                    "->extend(~p50:c|$c.v:y|$y->percentile(0.5))");
            assertEquals(5, r.rowCount());
            double p50 = ((Number) r.rows().get(0).get(colIdx(r, "p50"))).doubleValue();
            // 50th percentile of [10,20,30,100,200] = 30
            assertEquals(30.0, p50, 0.01);
        }

        @Test
        @DisplayName("percentile — its p an if over literals, a constant, as 0.5 is (an internal error until 2026-12-19)")
        void testPercentileChosenByAnIf() {
            var r = executeRelation(NUMS +
                    "->extend(~p50:c|$c.v:y|$y->percentile(if(1 < 2, |0.5, |0.9)))");
            assertEquals(5, r.rowCount());
            double p50 = ((Number) r.rows().get(0).get(colIdx(r, "p50"))).doubleValue();
            // 50th percentile of [10,20,30,100,200] = 30, as testPercentile's
            assertEquals(30.0, p50, 0.01);
        }

        @Test
        @DisplayName("percentile-continuous — continuous 50th percentile (no-window)")
        void testPercentileContinuous() {
            var r = executeRelation(NUMS +
                    "->extend(~pc:c|$c.v:y|$y->percentile(0.5, true, true))");
            assertEquals(5, r.rowCount());
            double pc = ((Number) r.rows().get(0).get(colIdx(r, "pc"))).doubleValue();
            // percentile_cont(0.5) on [10,20,30,100,200] = 30
            assertEquals(30.0, pc, 0.01);
        }

        @Test
        @DisplayName("percentile-discrete — discrete 50th percentile (no-window)")
        void testPercentileDiscrete() {
            var r = executeRelation(NUMS +
                    "->extend(~pd:c|$c.v:y|$y->percentile(0.5, true, false))");
            assertEquals(5, r.rowCount());
            double pd = ((Number) r.rows().get(0).get(colIdx(r, "pd"))).doubleValue();
            // percentile_disc(0.5) on [10,20,30,100,200] = 30
            assertEquals(30.0, pd, 0.01);
        }

        @Test
        @DisplayName("stdDevSample — windowed with partition")
        void testStdDevSampleWindowed() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p), ~sd:{p,w,r|$r.v}:y|$y->stdDevSample())");
            assertEquals(5, r.rowCount());
            // p=0: stddev_samp(10,20,30)=10.0, p=1: stddev_samp(100,200)≈70.71
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                double sd = ((Number) row.get(3)).doubleValue();
                if (p == 0)
                    assertEquals(10.0, sd, 0.01);
                else
                    assertEquals(70.71, sd, 0.5);
            }
        }

        @Test
        @DisplayName("variancePopulation — windowed with partition")
        void testVariancePopulationWindowed() {
            var r = executeRelation(NUMS +
                    "->extend(over(~p), ~vr:{p,w,r|$r.v}:y|$y->variancePopulation())");
            assertEquals(5, r.rowCount());
            // p=0: var_pop(10,20,30)=66.67, p=1: var_pop(100,200)=2500.0
            for (var row : r.rows()) {
                int p = ((Number) row.get(0)).intValue();
                double vr = ((Number) row.get(3)).doubleValue();
                if (p == 0)
                    assertEquals(66.67, vr, 0.5);
                else
                    assertEquals(2500.0, vr, 0.01);
            }
        }
    }

    @Nested
    @DisplayName("A condition over reducers: a figure given once its window holds enough values")
    class ConditionOverReducers {

        @Test
        @DisplayName("windowed: CASE over the frame's count and its average, each windowed")
        void windowed() {
            var r = executeRelation(NUMS + "->extend(over(~p, [~o->ascending()], rows(-1, 0)),"
                    + " ~m:{p,w,r|$r.v}:y|if($y->count() < 2, |[], |$y->average()))->sort([~p->ascending(), ~o->ascending()])");
            int m = colIdx(r, "m");
            // each partition's first row has one value in its frame: none
            assertEquals(java.util.Arrays.asList(null, 15.0, 25.0, null, 150.0), r.rows().stream()
                    .map(row -> row.get(m) == null ? null : ((Number) row.get(m)).doubleValue()).toList());
        }

        @Test
        @DisplayName("a window column's if with an empty arm: none, beside a number (the CASE's NULL, never an empty array)")
        void emptyArmInAWindowColumn() {
            var r = executeRelation(NUMS + "->extend(over(~p, [~o->ascending()]),"
                    + " ~g:{p,w,r|if($p->lag($r).v->toOne() == 10, |[], |$r.v->toOne() / $p->lag($r).v->toOne())})"
                    + "->sort([~p->ascending(), ~o->ascending()])");
            int g = colIdx(r, "g");
            // the first of each partition has no row before (none), the second of p 0 follows a 10 (none)
            assertEquals(java.util.Arrays.asList(null, null, 1.5, null, 2.0), r.rows().stream()
                    .map(row -> row.get(g) == null ? null : ((Number) row.get(g)).doubleValue()).toList());
        }

        @Test
        @DisplayName("a lag and a rank in a framed window: the partition's, the frame never written for them (SAP IQ and H2 refuse one)")
        void aLagReadsThePartitionNotTheFrame() {
            String q = NUMS + "->extend(over(~p, [~o->ascending()], rows(0, 0)), ~[x:{p,w,r|$p->lag($r).v}, k:{p,w,r|$p->rowNumber($r)}])"
                    + "->extend(over(~p, [~o->ascending()], rows(0, 0)), ~s:{p,w,r|$r.v}:y|$y->sum())"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            String sql = generateSql(q);
            assertTrue(sql.matches("(?s).*LAG\\([^)]*\\) OVER \\([^)]*\\).*") && !sql.matches("(?s).*LAG\\([^)]*\\) OVER \\([^)]*ROWS[^)]*\\).*"), sql);
            assertTrue(sql.contains("ROWS BETWEEN"), "the sum keeps its frame: " + sql);
            var r = executeRelation(q);
            int x = colIdx(r, "x");
            int k = colIdx(r, "k");
            int sm = colIdx(r, "s");
            // the row before in the partition, whatever the frame (which holds the row alone)
            assertEquals(java.util.Arrays.asList(null, 10, 20, null, 100), r.rows().stream()
                    .map(row -> row.get(x) == null ? null : ((Number) row.get(x)).intValue()).toList());
            assertEquals(List.of(1, 2, 3, 1, 2), r.rows().stream().map(row -> ((Number) row.get(k)).intValue()).toList());
            assertEquals(List.of(10, 20, 30, 100, 200), r.rows().stream().map(row -> ((Number) row.get(sm)).intValue()).toList());
        }

        @Test
        @DisplayName("grouped: CASE over the group's count and its sum")
        void grouped() {
            var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|if($y->count() < 3, |[], |$y->sum()))->sort(~p->ascending())");
            int s = colIdx(r, "s");
            assertEquals(java.util.Arrays.asList(60, null), r.rows().stream()
                    .map(row -> row.get(s) == null ? null : ((Number) row.get(s)).intValue()).toList());
        }
    }

    /**
     * A SCALAR AROUND REDUCERS (2026-12-19, PRs #362 to #364): a reduce body that is no reducer over the group's or the
     * window's own values is composed, each reducer over them the aggregate it is, and Pure's function around it --
     * arithmetic, a two-argument extreme, a one-element list -- the scalar's. A list that holds a reducer's value,
     * however it is built, is refused by name on every database ({@link ListsOfReducersReadAsAList}).
     */
    @Nested
    @DisplayName("A scalar around reducers: each reducer over its own values the aggregate it is, the rest Pure's function")
    class ScalarsAroundReducers {

        @Test
        @DisplayName("a scalar over several reducers, no condition: a group's range, its most less its least")
        void groupedRange() {
            var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|$y->max()->toOne() - $y->min()->toOne())->sort(~p->ascending())");
            int s = colIdx(r, "s");
            assertEquals(java.util.List.of(20, 100), r.rows().stream().map(row -> ((Number) row.get(s)).intValue()).toList());
        }

        /** {@code +} is {@code plus} over a list literal, and {@code plus} is also the sum reducer: until 2026-12-19
         *  {@code $y->sum() + 1} was taken for the sum of the list {@code [sum($y), 1]}, an internal error (PR #337's
         *  third review). A reducer over values that are not the group's own is Pure's function over them: the sum of
         *  the group's sum and one. */
        @Test
        @DisplayName("a reducer plus a constant: the group's sum, and one")
        void aReducerPlusAConstant() {
            var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|$y->sum() + 1)->sort(~p->ascending())");
            int s = colIdx(r, "s");
            assertEquals(java.util.List.of(61, 301), r.rows().stream().map(row -> ((Number) row.get(s)).intValue()).toList());
        }

        @Test
        @DisplayName("two reducers added: a group's most and its least")
        void twoReducersAdded() {
            var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|$y->max()->toOne() + $y->min()->toOne())->sort(~p->ascending())");
            int s = colIdx(r, "s");
            assertEquals(java.util.List.of(40, 300), r.rows().stream().map(row -> ((Number) row.get(s)).intValue()).toList());
        }

        @Test
        @DisplayName("windowed: a running sum plus a constant, and an average plus a Float")
        void aWindowedReducerPlusAConstant() {
            var r = executeRelation(NUMS + "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)),"
                    + " ~[s:{p,w,r|$r.v}:y|$y->sum() + 1, m:{p,w,r|$r.v}:y|$y->average()->toOne() + 0.5])"
                    + "->sort([~p->ascending(), ~o->ascending()])");
            int s = colIdx(r, "s");
            int m = colIdx(r, "m");
            assertEquals(java.util.List.of(11, 31, 61, 101, 301), r.rows().stream()
                    .map(row -> ((Number) row.get(s)).intValue()).toList());
            assertEquals(java.util.List.of(10.5, 15.5, 20.5, 100.5, 150.5), r.rows().stream()
                    .map(row -> ((Number) row.get(m)).doubleValue()).toList());
        }

        /** A one-element list is its element: {@code [$y->sum()]->plus()} is the group's sum. Until 2026-12-19 it was
         *  a list of one sum under an Integer's type, or a database's error or 0.0 under average's (PR #363's audit,
         *  M1). */
        @Test
        @DisplayName("a reducer over a one-element list of a reducer: that reducer's value, in a group and in a window")
        void aOneElementListOfAReducerIsItsElement() {
            String grouped = NUMS + "->groupBy(~p, ~s:x|$x.v:y|%s)->sort(~p->ascending())";
            assertEquals(List.of(60, 300), ints(executeRelation(grouped.formatted("[$y->sum()]->plus()")), "s"));
            assertEquals(List.of(30, 200), ints(executeRelation(grouped.formatted("[$y->max()->toOne()]->max()")), "s"));
            assertEquals(List.of(60.0, 300.0), doubles(executeRelation(grouped.formatted("[$y->sum()]->average()")), "s"));
            var running = executeRelation(NUMS + "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)),"
                    + " ~s:{p,w,r|$r.v}:y|[$y->sum()]->plus())->sort([~p->ascending(), ~o->ascending()])");
            assertEquals(List.of(10, 30, 60, 100, 300), ints(running, "s"));
        }

        /** {@code max} and {@code min} of two values share the extremes' names, which are reducers: until 2026-12-19
         *  {@code $y->sum()->max(100)} was an internal error (PR #363's audit, S1). */
        @Test
        @DisplayName("the larger or the smaller of a reducer and a constant: the two-argument extremes around the reducer")
        void theTwoArgumentExtremesAroundAReducer() {
            String grouped = NUMS + "->groupBy(~p, ~s:x|$x.v:y|%s)->sort(~p->ascending())";
            assertEquals(List.of(100, 300), ints(executeRelation(grouped.formatted("$y->sum()->max(100)")), "s"));
            assertEquals(List.of(60, 100), ints(executeRelation(grouped.formatted("$y->sum()->min(100)")), "s"));
            var running = executeRelation(NUMS + "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)),"
                    + " ~s:{p,w,r|$r.v}:y|$y->sum()->max(100))->sort([~p->ascending(), ~o->ascending()])");
            assertEquals(List.of(100, 100, 100, 100, 300), ints(running, "s"));
        }

        /** A list of several reducers' values read as a list by a function, in a group and over a window: refused by
         *  name on every database (the user's ruling, 2026-12-19: {@link ListsOfReducersReadAsAList}). Until then this
         *  test read Pure's function over their values: a membership and a join of their texts on every database; max,
         *  median, the smaller of a maximum and a minimum and an average in a group on DuckDB and SQLite, and over a
         *  window on DuckDB alone; SQLite refused a list holding a window's value by name, and H2 every list
         *  reduction. On Postgres, which no lane here runs, the same lists were computed in a query of their own: over
         *  a window {@code [$y->sum(), 100]->max()} answered 100 and 200 for the second partition's rows, where 300 is
         *  right for each (PR #362's fourth audit, M1); refused there too, pinned on the embedded Postgres by
         *  {@code ListsOfReducersPostgresTest}. On main, before this PR, a reduction over such a list was an internal
         *  error ("literals only"), while a membership in it answered (the fifth audit, S1). */
        @Test
        @DisplayName("a function over a list of reducers, in a group or over a window: refused by name on every database")
        void aFunctionOverAListOfReducers() {
            String grouped = NUMS + "->groupBy(~p, ~s:x|$x.v:y|%s)->sort(~p->ascending())";
            String windowed = NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|%s)"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            Map<String, String> readers = Map.of("[$y->sum(), 100]->max()", "max()",
                    "[$y->sum(), 100]->median()", "median()",
                    "[$y->sum(), 100]->contains(300)", "contains()",
                    "[$y->sum()->toString(), 'a']->joinStrings(',')", "joinStrings()",
                    "[$y->max()->toOne(), $y->min()->toOne()]->min()", "min()",
                    "[$y->sum(), 1]->average()", "average()");
            readers.forEach((reduce, reader) -> {
                refusedAsAList(grouped.formatted(reduce), reader);
                refusedAsAList(windowed.formatted(reduce), reader);
            });
        }

        /** An aggregate that reads no column, a count of the rows ({@code COUNT(*)}) or a sum over a constant ({@code
         *  SUM(1)}), in a list a function reduces: a database that reads the list in a query of its own computes such an
         *  aggregate over that query's one row, 1 for every group, and an aggregate of no group at all one row for each
         *  source row (PR #362's third audit, M1, on SQLite; its fourth, M1, on Postgres). Refused by name on every
         *  database, as is every list that holds a reducer's value, the count of a column among them (the user's
         *  rulings, 2026-12-19 and 2026-12-20). Until then DuckDB answered each (3, 2 for each group, 5 for the
         *  aggregate), SQLite the count of a column alone, and H2 none. A sort's pick is named by its outer reader,
         *  {@code at}: the refusal names the function that reads the list, the outermost where two do. */
        @Test
        @DisplayName("an aggregate that reads no column, in a list, or a column's count: refused by name on every database")
        void anAggregateThatReadsNoColumnInAList() {
            String grouped = NUMS + "->groupBy(~p, ~s:%s:y|%s)->sort(~p->ascending())";
            refusedAsAList(grouped.formatted("x|$x", "[$y->count(), 0]->max()"), "max()");
            refusedAsAList(grouped.formatted("x|1", "[$y->sum(), 0]->max()"), "max()");
            refusedAsAList(grouped.formatted("x|$x", "[$y->count(), 0]->sort()->at(1)"), "at()");
            refusedAsAList(NUMS + "->aggregate(~s:x|$x:y|[$y->count(), 0]->max())", "max()");
            // a count of a column reads it, and is refused the same: the line is the list, whatever its reducer reads
            refusedAsAList(grouped.formatted("x|$x.v", "[$y->count(), 0]->max()"), "max()");
            refusedAsAList(NUMS + "->aggregate(~s:x|$x.v:y|[$y->count(), 0]->max())", "max()");
        }

        /** A hash of a reducer's value: SQLite digests the value in a subquery of its own, where an aggregate that
         *  reads no column, and a window, would be computed over one row (each group's count hashed as 1, each row's
         *  own value hashed for its partition's: PR #362's third audit, M1's measure and S3). Refused there by name; a
         *  hash of a column's aggregate in a group is the group's. H2 writes no signed 64-bit hash, and refuses it by
         *  name. */
        @Test
        @DisplayName("a hash of a reducer: the group's or the window's, or refused by name where it would read one row")
        void aHashOfAReducer() {
            String grouped = NUMS + "->groupBy(~p, ~s:%s:y|%s)->sort(~p->ascending())";
            String windowed = NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|$y->hashCode())"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            List<String> noColumnOrWindow = List.of(grouped.formatted("x|$x", "$y->count()->hashCode()"),
                    grouped.formatted("x|1", "$y->hashCode()"), windowed);
            if ("h2".equals(backend().name())) {
                for (String q : noColumnOrWindow) {
                    var e = assertThrows(DialectCapability.class, () -> executeRelation(q), q);
                    assertTrue(e.getMessage().contains("hashCode reached a dialect without a spelling"),
                            e.getMessage());
                }
                return;
            }
            String countHashed = grouped.formatted("x|$x.v", "$y->count()->hashCode()");
            List<String> countsHashed = texts(executeRelation(countHashed), "s");
            List<String> valuesHashed = texts(executeRelation(grouped.formatted("x|$x.v", "$y->hashCode()")), "s");
            assertEquals(2, countsHashed.stream().distinct().count(), countsHashed.toString());
            assertEquals(2, valuesHashed.stream().distinct().count(), valuesHashed.toString());
            if ("sqlite".equals(backend().name())) {
                for (String q : noColumnOrWindow) {
                    var e = assertThrows(DialectCapability.class, () -> executeRelation(q), q);
                    assertTrue(e.getMessage().contains("a hash of an aggregate that reads no column")
                            || e.getMessage().contains("a hash of a window's value"), e.getMessage());
                }
                return;
            }
            // a count of the rows is the count of a column here: the same hash
            assertEquals(countsHashed, texts(executeRelation(noColumnOrWindow.get(0)), "s"));
            assertEquals(2, texts(executeRelation(noColumnOrWindow.get(1)), "s").stream().distinct().count());
            // each row of a partition: its partition's hash, the group's
            List<String> perRow = texts(executeRelation(windowed), "s");
            assertEquals(List.of(valuesHashed.get(0), valuesHashed.get(0), valuesHashed.get(0), valuesHashed.get(1),
                    valuesHashed.get(1)), perRow);
        }

        /** A list computed from a reducer's value (a split of its text): refused by name on every database, as is every
         *  list that holds a reducer's value, however it is built (the user's ruling of 2026-12-20, "Yes go ahead with
         *  the broad rule for 362": {@link ListsOfReducersReadAsAList}), whatever its reducer reads. Until then DuckDB
         *  answered each (3, 2 for a group's split, one piece on each row for a window's); SQLite answered the split of
         *  a column's join and refused by name the split of a constant's join and of a window's sum, which it would
         *  compute over one row (measured 2026-12-19 with its check switched off: 1, 1 where 3, 2 is right, and each
         *  row's own value); H2 refused each, writing no list function; and Postgres answered the split of a
         *  constant's join joined again {@code a, a} where {@code a-a-a, a-a} is right (PR #362's fifth audit, M2). On
         *  main, before this PR, a reduction over the split was an internal error ("literals only"). */
        @Test
        @DisplayName("a list computed from a reducer's value: refused by name on every database")
        void aListComputedFromAReducersValue() {
            refusedAsAList(NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|$y->joinStrings(',')->split(',')->size())"
                    + "->sort(~p->ascending())", "size()");
            refusedAsAList(NUMS + "->groupBy(~p, ~s:x|'a':y|$y->joinStrings(',')->split(',')->size())"
                    + "->sort(~p->ascending())", "size()");
            refusedAsAList(NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|$y->sum()->toString()->split('1')->size())"
                    + "->sort([~p->ascending(), ~o->ascending()])", "size()");
        }

        /** A reducer's value under a spelling SQLite writes as a query of its own, which reads its operand there: a
         *  digest, a base64 encoding or decoding, a text distance or similarity, a regular expression's match, a Float
         *  parsed from text. An aggregate that reads no column (a join of a constant), and a window, would be computed
         *  over that query's one row: SQLite answered the digest of {@code a} for each group where {@code aaa} and
         *  {@code aa} are joined, 1.0 for each group's parse of {@code 111} and {@code 11}, each row's own value for
         *  its partition's (PR #362's fourth audit, S1, the same on main). Refused there by name since 2026-12-20, PR
         *  #362's fifth round; one that reads a column is the group's, computed in the enclosing select, and answers.
         *  DuckDB answers each; H2 the spellings it writes (it writes no base64, refused by name, and its text
         *  distances are a follow-up). */
        @Test
        @DisplayName("a reducer's value under a digest, base64, a text distance, a match or a parse: the group's or the window's, or refused by name where it would read one row")
        void aReducersValueUnderASpellingOfItsOwn() {
            String constant = NUMS + "->groupBy(~p, ~s:x|'%s':y|$y->joinStrings()->%s)->sort(~p->ascending())";
            String column = NUMS + "->groupBy(~p, ~s:x|$x.p->toString():y|$y->joinStrings()->%s)"
                    + "->sort(~p->ascending())";
            String windowed = NUMS + "->extend(over(~p), ~s:{p,w,r|'%s'}:y|$y->joinStrings()->%s)"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            String hash = "hash(meta::pure::functions::hash::HashType.%s)";
            // each spelling: the constant joined (its group's and its partition's: three times, then twice), what
            // SQLite's refusal names, the answers over the constant's joins, over the column's ('000' and '11'), and
            // H2's (the Java database's): it answers, refuses by name, or writes a function it has not (a follow-up,
            // not run there)
            enum OnTheJavaDatabase { ANSWERS, REFUSED, UNWRITTEN }
            record Spelling(String call, String letter, String what, List<String> joined, List<String> columns,
                    OnTheJavaDatabase onTheJavaDatabase) {
            }
            List<Spelling> spellings = List.of(
                    new Spelling(hash.formatted("MD5"), "a", "a digest of",
                            List.of("47bce5c74f589f4867dbd57e9ca9f808", "4124bc0a9335c27f086f24ba207a4912"),
                            List.of("c6f057b86584942e415435ffb1fa93d4", "6512bd43d9caa6e02c990b0a82652dca"),
                            OnTheJavaDatabase.ANSWERS),
                    new Spelling(hash.formatted("SHA1"), "a", "a digest of",
                            List.of("7e240de74fb1ed08fa08d38063f6a6a91462a815",
                                    "e0c9035898dd52fc65c41454cec9c4d2611bfb37"),
                            List.of("8aefb06c426e07a0a671a1e2488b4858d694a730",
                                    "17ba0791499db908433b80f37c5fbc89b870084b"),
                            OnTheJavaDatabase.ANSWERS),
                    new Spelling(hash.formatted("SHA256"), "a", "a digest of",
                            List.of("9834876dcfb05cb167a5c24953eba58c4ac89b1adf57f28f2f9d09af107ee8f0",
                                    "961b6dd3ede3cb8ecbaacbd68de040cd78eb2ed5889130cceb4c49268ea4d506"),
                            List.of("2ac9a6746aca543af8dff39894cfe8173afba21eb01c6fae33d52947222855ef",
                                    "4fc82b26aecb47d2868c4efbe3581732a3e7cbcc6c2efb32062c08170a05eeb8"),
                            OnTheJavaDatabase.ANSWERS),
                    new Spelling("encodeBase64()", "a", "a base64 encoding of", List.of("YWFh", "YWE="),
                            List.of("MDAw", "MTE="), OnTheJavaDatabase.REFUSED),
                    new Spelling("encodeBase64()->decodeBase64()", "a", "a base64 decoding of", List.of("aaa", "aa"),
                            List.of("000", "11"), OnTheJavaDatabase.REFUSED),
                    new Spelling("levenshteinDistance('aaa')", "a", "a text distance over", List.of("0", "1"),
                            List.of("3", "3"), OnTheJavaDatabase.UNWRITTEN),
                    new Spelling("matches('a{3}|0{3}')", "a", "a regular expression's match of",
                            List.of("true", "false"), List.of("true", "false"), OnTheJavaDatabase.ANSWERS),
                    new Spelling("parseFloat()", "1", "a Float parsed from", List.of("111.0", "11.0"),
                            List.of("0.0", "11.0"), OnTheJavaDatabase.ANSWERS));
            for (Spelling sp : spellings) {
                String grouped = constant.formatted(sp.letter(), sp.call());
                String perRow = windowed.formatted(sp.letter(), sp.call());
                String columns = column.formatted(sp.call());
                if ("h2".equals(backend().name()) && sp.onTheJavaDatabase() != OnTheJavaDatabase.ANSWERS) {
                    for (String q : sp.onTheJavaDatabase() == OnTheJavaDatabase.REFUSED
                            ? List.of(grouped, perRow, columns) : List.<String>of()) {
                        var e = assertThrows(DialectCapability.class, () -> executeRelation(q), q);
                        assertTrue(e.getMessage().contains("reached H2, which has no"), e.getMessage());
                    }
                    continue;
                }
                assertEquals(sp.columns(), texts(executeRelation(columns), "s"), columns);
                if ("sqlite".equals(backend().name())) {
                    var noColumn = assertThrows(DialectCapability.class, () -> executeRelation(grouped), grouped);
                    assertEquals(sp.what() + " an aggregate that reads no column (a count of the rows, a reducer over a"
                            + " constant) reached SQLite, which reads it in a query of its own, where the aggregate"
                            + " would be computed over one row", noColumn.getMessage(), grouped);
                    var window = assertThrows(DialectCapability.class, () -> executeRelation(perRow), perRow);
                    assertEquals(sp.what() + " a window's value reached SQLite, which reads it in a query of its own,"
                            + " where the window would be computed over one row", window.getMessage(), perRow);
                    continue;
                }
                assertEquals(sp.joined(), texts(executeRelation(grouped), "s"), grouped);
                assertEquals(List.of(sp.joined().get(0), sp.joined().get(0), sp.joined().get(0), sp.joined().get(1),
                        sp.joined().get(1)), texts(executeRelation(perRow), "s"), perRow);
            }
            // a text similarity, its answer a fraction: 1 and 8.2 / 9 over the constant's joins, none over the column's
            String similar = "jaroWinklerSimilarity('aaa')";
            String grouped = constant.formatted("a", similar);
            String perRow = windowed.formatted("a", similar);
            switch (backend().name()) {
                case "h2" -> {
                    // a follow-up: H2's dialect writes a function H2 has not
                }
                case "sqlite" -> {
                    assertEquals(List.of(0.0, 0.0), doubles(executeRelation(column.formatted(similar)), "s"));
                    var noColumn = assertThrows(DialectCapability.class, () -> executeRelation(grouped), grouped);
                    assertTrue(noColumn.getMessage().startsWith("a text similarity over an aggregate that reads no"
                            + " column"), noColumn.getMessage());
                    var window = assertThrows(DialectCapability.class, () -> executeRelation(perRow), perRow);
                    assertTrue(window.getMessage().startsWith("a text similarity over a window's value"),
                            window.getMessage());
                }
                default -> {
                    assertEquals(List.of(0.0, 0.0), doubles(executeRelation(column.formatted(similar)), "s"));
                    List<Double> joined = doubles(executeRelation(grouped), "s");
                    List<Double> rows = doubles(executeRelation(perRow), "s");
                    assertEquals(1.0, joined.get(0), 1e-12);
                    assertEquals(8.2 / 9, joined.get(1), 1e-12);
                    assertEquals(5, rows.size());
                    for (int i = 0; i < 5; i++) {
                        assertEquals(i < 3 ? 1.0 : 8.2 / 9, rows.get(i), 1e-12, perRow);
                    }
                }
            }
        }

        /** A list function that reads its list again inside its lambda (removeDuplicates and distinct keep each value's
         *  first place by its position in the list, written again in the lambda's body, {@code EqForm.firstOfEach}):
         *  over a window, a list of reducers' values is refused by name on every database, as in a group (the user's
         *  rulings, 2026-12-19 and 2026-12-20: {@link ListsOfReducersReadAsAList}), over a partition, a running frame
         *  or the whole relation. Until then DuckDB answered each (the window's walk enters the lambda's body, where it
         *  had left that copy's reducer bare, a binder error: PR #362's third audit, S1), SQLite refused a list holding
         *  a window's value by name, and H2 every list function. The refusal names the outermost function that reads
         *  such a list: since 2026-12-20, when a list built by a function is refused as a literal is, the function
         *  after removeDuplicates or distinct, which reads the list they build. */
        @Test
        @DisplayName("over a window, a list of reducers read again in a lambda: refused by name on every database")
        void aWindowedReducerReadAgainInALambda() {
            String windowed = NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|%s)"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            String running = NUMS + "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)), ~s:{p,w,r|$r.v}:y|%s)"
                    + "->sort([~p->ascending(), ~o->ascending()])";
            String whole = NUMS + "->extend(~s:c|$c.v:y|%s)->sort([~p->ascending(), ~o->ascending()])";
            refusedAsAList(windowed.formatted("[$y->sum(), 300]->removeDuplicates()->size()"), "size()");
            refusedAsAList(windowed.formatted("[$y->sum(), 100]->distinct()->size()"), "size()");
            refusedAsAList(windowed.formatted("[$y->sum(), 300]->removeDuplicates()->at(0)"), "at()");
            refusedAsAList(windowed.formatted("[$y->sum(), 300]->removeDuplicates()->contains(60)"), "contains()");
            refusedAsAList(windowed.formatted("[$y->sum(), $y->sum()]->removeDuplicates()->size()"), "size()");
            refusedAsAList(running.formatted("[$y->sum(), 30]->removeDuplicates()->size()"), "size()");
            refusedAsAList(whole.formatted("[$y->sum(), 100]->distinct()->size()"), "size()");
        }
    }

    /**
     * A LIST THAT HOLDS A REDUCER'S VALUE (the user's rulings of 2026-12-19, "option A", the first of the three choices
     * PR #362's fourth audit put, and of 2026-12-20, "Yes go ahead with the broad rule for 362"; register row
     * {@code lists-of-reducers-refused}): no list that holds a reducer's value goes to the database, however it is
     * built (a literal, {@code concatenate}, {@code add}, {@code split}, {@code toOneMany}, an {@code if} or a cast
     * that yields one), on every database, refused by name when the query is planned, until a design computes each
     * reducer a level below the function around it. Some databases compute a list read as a list in a query of their
     * own (Postgres's {@code unnest}, SQLite's {@code json_each}), where a count of the rows or a window is computed
     * over that query's one row: a wrong answer with no warning (PR #362's third and fourth audits, M1 each, for a
     * literal; its fifth, M2, for a list a function builds). The refusal names its reducer, the function that reads the
     * list (the outermost, where two do) and the way round; for an extreme of numbers or dates, the two-argument form
     * beside it. What reads no list keeps its answer: the arithmetic the parser writes over a list
     * ({@code $y->sum() + 1} is {@code plus([sum($y), 1])}), a one-element list, a reducer's value that a list function
     * reads, the two-argument extremes, a list holding no reducer's value.
     */
    @Nested
    @DisplayName("A list that holds a reducer's value, however built: refused by name, the way round named")
    class ListsOfReducersReadAsAList {

        /** Two functions of a user's over Integers: the largest, and the larger of a total and a floor. */
        private static final String FUNCTIONS = """

                ###Pure
                function test::reducers::largest(values: Integer[*]): Integer[1]
                {
                  $values->max()->toOne()
                }
                function test::reducers::atLeast(total: Integer[1], floor: Integer[1]): Integer[1]
                {
                  [$total, $floor]->max()->toOne()
                }
                """;

        private final String grouped = NUMS + "->groupBy(~p, ~s:x|$x.v:y|%s)->sort(~p->ascending())";
        private final String windowed = NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|%s)"
                + "->sort([~p->ascending(), ~o->ascending()])";

        /** {@code query} refused by its list, holding {@code reducer}'s value, read as a list by {@code reader}: the
         *  refusal word for word, an extreme of numbers ({@code max()}, {@code min()}) naming its two-argument form. */
        private void refused(String query, String reducer, String reader) {
            refused(() -> executeRelation(query), query, reducer, reader);
        }

        private void refused(Executable run, String query, String reducer, String reader) {
            String extreme = reader.equals("max()") || reader.equals("min()") ? reader.substring(0, 3) : null;
            refused(run, query, reducer, reader, extreme == null ? "" : "; or, for two values, use the two-argument "
                    + extreme + "(), which reads no list ($y->count()->" + extreme + "(0))");
        }

        private void refused(Executable run, String query, String reducer, String reader, String extremes) {
            ModelException refused = assertThrows(ModelException.class, run, query);
            assertEquals("a list that holds a reducer's value (" + reducer + "), read as a list by " + reader
                    + ", is not supported yet: compute each total in a column of its own first (for example with"
                    + " extend, or a second groupBy), then combine them" + extremes, refused.getMessage(), query);
        }

        @Test
        @DisplayName("max: refused in a group, over a window and in an aggregate, whatever the reducer reads")
        void max() {
            refused(grouped.formatted("[$y->sum(), 100]->max()"), "sum()", "max()");
            refused(windowed.formatted("[$y->sum(), 100]->max()"), "sum()", "max()");
            refused(NUMS + "->groupBy(~p, ~s:x|$x:y|[$y->count(), 0]->max())", "count()", "max()");
            refused(NUMS + "->aggregate(~s:x|$x.v:y|[$y->count(), 0]->max())", "count()", "max()");
        }

        @Test
        @DisplayName("median: refused in a group and over a window")
        void median() {
            refused(grouped.formatted("[$y->sum(), 100]->median()"), "sum()", "median()");
            refused(windowed.formatted("[$y->sum(), 100]->median()"), "sum()", "median()");
        }

        @Test
        @DisplayName("contains: a membership in a list of reducers' values, refused in a group and over a window")
        void contains() {
            refused(grouped.formatted("[$y->sum(), 100]->contains(300)"), "sum()", "contains()");
            refused(windowed.formatted("[$y->max()->toOne(), $y->min()->toOne()]->contains(10)"), "max()",
                    "contains()");
        }

        @Test
        @DisplayName("removeDuplicates, then size: refused in a group and over a window, named by size")
        void removeDuplicatesThenSize() {
            refused(grouped.formatted("[$y->sum(), 300]->removeDuplicates()->size()"), "sum()", "size()");
            refused(windowed.formatted("[$y->sum(), 300]->removeDuplicates()->size()"), "sum()", "size()");
        }

        @Test
        @DisplayName("joinStrings: a join of a reducer's text and a constant, refused in a group and over a window")
        void joinStrings() {
            refused(grouped.formatted("[$y->sum()->toString(), 'a']->joinStrings(',')"), "sum()", "joinStrings()");
            refused(windowed.formatted("[$y->sum()->toString(), 'a', 'b']->joinStrings(',')"), "sum()",
                    "joinStrings()");
        }

        /** A form of its own over a reducer's value: a fold from a count names the reducer and the fold (until
         *  2026-12-20 it was refused as a read of the group's values themselves, which it is not: PR #362's fourth
         *  audit, nit 1); a fold over a list of reducers' values, written or built, is refused as every such list,
         *  named by the fold; a slice of one is named by the function that reads the slice. */
        @Test
        @DisplayName("a fold from a reducer's value, a fold or a slice of a list of them: refused by name")
        void aFormOverAReducersValue() {
            String counted = NUMS + "->groupBy(~p, ~s:x|$x:y|%s)->sort(~p->ascending())";
            String fold = counted.formatted("[1, 2]->fold({e: Integer[1], a: Integer[1]| $a + $e}, $y->count())");
            ModelException refused = assertThrows(ModelException.class, () -> executeRelation(fold), fold);
            assertEquals("a reducer's value (count()), read by fold, is not supported yet: compute each total in a"
                    + " column of its own first (for example with extend, or a second groupBy), then combine them",
                    refused.getMessage());
            refused(counted.formatted("[$y->count(), 0, 5]->fold({e: Integer[1], a: Integer[1]| $a + $e}, 0)"),
                    "count()", "fold");
            refused(counted.formatted("$y->count()->concatenate(0)->fold({e: Integer[1], a: Integer[1]| $a + $e}, 0)"),
                    "count()", "fold");
            refused(counted.formatted("[$y->count(), 0, 5]->slice(0, 2)->at(0)"), "count()", "at()");
        }

        /** isDistinct over a list of reducers' values: SQLite raised its own "misuse of aggregate" (and "of window
         *  function") over it until the ruling (PR #362's fourth audit, nit 2); refused by name on every database. */
        @Test
        @DisplayName("isDistinct over a list of reducers' values: refused by name in a group and over a window")
        void isDistinct() {
            refused(NUMS + "->groupBy(~p, ~s:x|$x:y|[$y->count(), 3]->isDistinct())->sort(~p->ascending())",
                    "count()", "isDistinct()");
            refused(windowed.formatted("[$y->sum(), 60]->isDistinct()"), "sum()", "isDistinct()");
        }

        /** A user's function is inlined before the lowering (G½): its list is refused, named by the function that
         *  reads it in the body, whether the caller writes the list or the function does. */
        @Test
        @DisplayName("a user's function over the list, or one that writes it: refused, named by what reads the list")
        void aUsersFunction() {
            for (String reduce : List.of("[$y->sum(), 100]->test::reducers::largest()",
                    "$y->sum()->test::reducers::atLeast(100)")) {
                String query = grouped.formatted(reduce);
                refused(() -> Lean.run(getCompletePureModelWithRuntime() + FUNCTIONS, query, "test::TestRuntime",
                        connection), query, "sum()", "max()");
            }
        }

        /** A list a function builds from a reducer's value is refused as a literal is (the user's ruling of
         *  2026-12-20, "Yes go ahead with the broad rule for 362"): until then it reached the database, where Postgres
         *  answered {@code $y->count()->concatenate(0)->max()} 1, 1 where 3, 2 is right (PR #362's fifth audit, M2; its
         *  table is {@code ListsOfReducers.REFUSED}'s, on every database and on the embedded Postgres). An {@code if}
         *  or a cast that yields such a list is one too, named by what reads it. Only an extreme of numbers or dates
         *  has a two-argument form: the smaller of two counts names it, the larger of two texts does not. A list a
         *  {@code map} or a {@code range} builds, or a {@code let} binds, is one too. */
        @Test
        @DisplayName("a list built from a reducer's value, under an if or a cast too: refused, named by what reads it")
        void aListBuiltFromAReducersValue() {
            refused(grouped.formatted("$y->sum()->concatenate(100)->max()"), "sum()", "max()");
            refused(windowed.formatted("$y->sum()->concatenate(100)->max()"), "sum()", "max()");
            refused(grouped.formatted("[0, 1]->add($y->count())->min()"), "count()", "min()");
            refused(grouped.formatted("$y->sum()->toOneMany()->median()"), "sum()", "median()");
            refused(grouped.formatted("$y->sum()->toString()->split('0')->size()"), "sum()", "size()");
            refused(grouped.formatted("if($y->count() > 2, |$y->count()->concatenate(0), |[1, 2])->max()"), "count()",
                    "max()");
            refused(grouped.formatted("$y->count()->concatenate(0)->cast(@Number)->max()"), "count()", "max()");
            refused(grouped.formatted("[1, 2]->map(i|$i + $y->count())->max()"), "count()", "max()");
            refused(grouped.formatted("range($y->count())->size()"), "count()", "size()");
            // a list a let binds: the let's value substituted where it is read before the lowering (G½)
            refused(NUMS + "->groupBy(~p, ~s:x|$x:{y|let c = $y->count(); [$c, 0]->max();})", "count()", "max()");
            refused(NUMS + "->groupBy(~p, ~s:x|$x:{y|let l = $y->count()->concatenate(0); $l->contains(3);})",
                    "count()", "contains()");
            String texts = NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|%s)->sort(~p->ascending())";
            refused(() -> executeRelation(texts.formatted("[$y->joinStrings(), 'a']->max()")),
                    texts.formatted("[$y->joinStrings(), 'a']->max()"), "joinStrings()", "max()", "");
        }

        /** The line the ruling draws: arithmetic is no read of a list, however it is spelled, and a list that holds no
         *  reducer's value is the scalar's. Each answered on every database. */
        @Test
        @DisplayName("what reads no list keeps its answer: arithmetic however spelled, a list holding no reducer's value")
        void whatReadsNoListKeepsItsAnswer() {
            // $y->sum() + 1 is plus([sum($y), 1]): the same call, written either way
            assertEquals(List.of(61, 301), ints(executeRelation(grouped.formatted("[$y->sum(), 1]->plus()")), "s"));
            assertEquals(List.of(61.5, 301.5), doubles(executeRelation(grouped.formatted("[$y->sum(), 1.5]->plus()")),
                    "s"));
            assertEquals(List.of(120, 600), ints(executeRelation(grouped.formatted("$y->sum() * 2")), "s"));
            assertEquals(List.of(20.0, 150.0), doubles(executeRelation(grouped.formatted("$y->sum() / $y->count()")),
                    "s"));
            assertEquals(List.of("102030!", "100200!"), texts(executeRelation(NUMS
                    + "->groupBy(~p, ~s:x|$x.v->toString():y|$y->joinStrings() + '!')->sort(~p->ascending())"), "s"));
            // a list that holds no reducer's value, the reducer's value the needle
            assertEquals(List.of("true", "false"), texts(executeRelation(grouped.formatted("$y->sum()->in([60, 70])")),
                    "s"));
            assertEquals(List.of("true", "true", "true", "false", "false"),
                    texts(executeRelation(windowed.formatted("$y->sum()->in([60, 70])")), "s"));
        }
    }

    /**
     * A REDUCER OVER VALUES THAT READ NONE OF THE ROWS (2026-12-19, PR #364's audit, M1 and S1): a literal, a value the
     * database computes once or a query's parameter in the values' place is Pure's function over those values, the
     * same for every group or row. Until then such a reducer was taken for the aggregate of the group's values, its
     * own values read as an option: {@code 'a'->joinStrings()} joined the group's values with {@code a},
     * {@code 5->uniqueValueOnly()} answered the group's own value, SQLite's {@code 5->max()} the group's largest.
     */
    @Nested
    @DisplayName("A reducer over values that read none of the rows: Pure's function over them, for every group or row")
    class ReducersOverValuesThatReadNoRow {

        private Lean.Result grouped(String reduce) {
            return executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|" + reduce + ")->sort(~p->ascending())");
        }

        @Test
        @DisplayName("a constant joined: the constant, written alone, in a list or chosen by an if, in a group and in a window")
        void aConstantJoined() {
            for (String values : List.of("'a'", "['a']", "if(1 < 2, |'a', |'b')")) {
                var grouped = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|" + values
                        + "->joinStrings())->sort(~p->ascending())");
                assertEquals(List.of("a", "a"), texts(grouped, "s"), values);
                var windowed = executeRelation(NUMS + "->extend(over(~p, ~o->ascending(), unbounded()->rows(0)),"
                        + " ~s:{p,w,r|$r.v->toString()}:y|" + values + "->joinStrings())->sort([~p->ascending(), ~o->ascending()])");
                assertEquals(List.of("a", "a", "a", "a", "a"), texts(windowed, "s"), values);
            }
            var computed = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|('a' + 'b')->joinStrings())"
                    + "->sort(~p->ascending())");
            assertEquals(List.of("ab", "ab"), texts(computed, "s"));
            var listed = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|['a', 'b']->joinStrings('-'))"
                    + "->sort(~p->ascending())");
            assertEquals(List.of("a-b", "a-b"), texts(listed, "s"));
        }

        @Test
        @DisplayName("a constant's only value: the constant, never the group's own")
        void aConstantsOnlyValue() {
            for (String reduce : List.of("5->uniqueValueOnly()", "if(1 < 2, |5, |6)->uniqueValueOnly()", "[5]->uniqueValueOnly(7)")) {
                var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.p:y|" + reduce + ")->sort(~p->ascending())");
                assertEquals(List.of(5, 5), ints(r, "s"), reduce);
            }
        }

        @Test
        @DisplayName("a constant's extremes, mean, sum and first: the constant's, never the group's")
        void aConstantsExtremesAndMean() {
            assertEquals(List.of(5, 5), ints(grouped("5->max()"), "s"));
            assertEquals(List.of(5, 5), ints(grouped("if(1 < 2, |5, |6)->max()"), "s"));
            assertEquals(List.of(500, 500), ints(grouped("if(1 < 2, |500, |6)->min()"), "s"));
            assertEquals(List.of(5.0, 5.0), doubles(grouped("5->average()"), "s"));
            assertEquals(List.of(6, 6), ints(grouped("[1, 2, 3]->sum()"), "s"));
            assertEquals(List.of(5, 5), ints(grouped("5->first()"), "s"));
        }

        /** The hash of a constant is the hash it has outside an aggregate, the same for every group (until 2026-12-19
         *  each group's values hashed). H2 writes no signed 64-bit hash, in an aggregate or outside one: refused there
         *  by name. */
        @Test
        @DisplayName("a constant's hash: its hash outside an aggregate, the same for every group")
        void aConstantsHash() {
            for (String values : List.of("5", "if(1 < 2, |5, |6)")) {
                if ("h2".equals(backend().name())) {
                    assertThrows(DialectCapability.class, () -> grouped(values + "->hashCode()"), values);
                    continue;
                }
                String outside = String.valueOf(executeRelation("|5->hashCode()").rows().get(0).get(0));
                assertEquals(List.of(outside, outside), texts(grouped(values + "->hashCode()"), "s"), values);
            }
        }

        /** An aggregate whose every column reads none of the rows is one row, of no source: until 2026-12-19 it was
         *  one row for each row of its source, and none for none. */
        @Test
        @DisplayName("an aggregate of values that read none of the rows: one row, even over no rows")
        void anAggregateOfValuesThatReadNoRowIsOneRow() {
            assertEquals(List.of(6), ints(executeRelation(NUMS + "->aggregate(~s:x|$x.v:y|[1, 2, 3]->sum())"), "s"));
            assertEquals(List.of("a"), texts(executeRelation(NUMS
                    + "->aggregate(~s:x|$x.v->toString():y|'a'->joinStrings())"), "s"));
            assertEquals(List.of("a"), texts(executeRelation(NUMS
                    + "->filter(r|$r.p > 5)->aggregate(~s:x|$x.v->toString():y|'a'->joinStrings())"), "s"));
            var beside = executeRelation(NUMS + "->aggregate(~[s:x|$x.v:y|$y->sum(), t:x|$x.v:y|[1, 2, 3]->sum()])");
            assertEquals(List.of(360), ints(beside, "s"));
            assertEquals(List.of(6), ints(beside, "t"));
        }

        /** A query's parameter in the values' place is Pure's function over its value: until 2026-12-19
         *  {@code $s->joinStrings()} joined the group's values with {@code s}. Each query written whole, so the parser
         *  equivalence corpus reads it. */
        @Test
        @DisplayName("a query's parameter reduced: Pure's function over its value, in a group and in an aggregate")
        void aQueryParametersValueReduced() {
            String grouped = """
                    {s: String[1] | #TDS
                        p, v
                        0, 10
                        0, 20
                        1, 100
                    #->groupBy(~p, ~j: x | $x.v->toString() : y | $s->joinStrings())->sort(~p->ascending())}
                    """;
            assertEquals(List.of("0|q", "1|q"), rows(service(grouped, Map.of("s", "q"))));
            String whole = """
                    {s: String[1] | #TDS
                        p, v
                        0, 10
                        1, 100
                    #->aggregate(~j: x | $x.v->toString() : y | $s->joinStrings())}
                    """;
            assertEquals(List.of("q"), rows(service(whole, Map.of("s", "q"))));
        }

        /** What has no spelling yet is refused by name, never another reduction's answer: a reducer the aggregation
         *  alone computes (count: until 2026-12-19 a database's error or an internal one), one whose SQL over one value
         *  is an aggregate (stdDevSample, which would reduce the group's rows), and a pivot's cell that reads no row. */
        @Test
        @DisplayName("refused by name: count or a statistic over values that read no row, and a pivot of a constant")
        void refusedByName() {
            for (String reduce : List.of("5->count()", "[1, 2, 3]->count()", "5->stdDevSample()")) {
                ModelException refused = assertThrows(ModelException.class, () -> grouped(reduce), reduce);
                assertTrue(refused.getMessage().contains("over values that read none of the group's or the window's"
                        + " rows"), refused.getMessage());
            }
            ModelException pivoted = assertThrows(ModelException.class, () -> executeRelation(NUMS
                    + "->select(~[p, v])->pivot(~p, ~s:x|$x.v->toString():y|'a'->joinStrings())"));
            assertTrue(pivoted.getMessage().contains("a pivot's aggregate 's' is one reducer over its group's values"),
                    pivoted.getMessage());
        }
    }

    /**
     * A REDUCER'S AND A WINDOW FUNCTION'S ARGUMENTS, EACH READ BY ITS PLACE in the signature (2026-12-19, PRs #362 to
     * #364). The first is the values, the group's or the window's own; a later one in a Boolean place is a flag, a
     * literal; in any other place a constant: a value that reads no row, or a query's parameter, bound there. Until then
     * each was read by its kind: a Boolean in a default's place was taken for a flag, a list or a query's parameter for
     * the values.
     */
    @Nested
    @DisplayName("A reducer's and a window function's arguments: each read by its place in the signature")
    class ArgumentsByPlace {

        @Test
        @DisplayName("a Boolean in a default's place is a value, not a flag: uniqueValueOnly(false) over Booleans")
        void aBooleanDefaultIsAValue() {
            var r = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v > 15:y|$y->uniqueValueOnly(false))->sort(~p->ascending())");
            // p 0: false, true, true (no only value: the default); p 1: true, true
            assertEquals(List.of("false", "true"), texts(r, "s"));
        }

        @Test
        @DisplayName("a constant written as a one-element list: its element")
        void aConstantAsAOneElementList() {
            var median = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v:y|$y->percentile([0.5]))->sort(~p->ascending())");
            assertEquals(List.of(20.0, 150.0), doubles(median, "s"));
            var joined = executeRelation(NUMS + "->groupBy(~p, ~s:x|$x.v->toString():y|$y->joinStrings(['-']))"
                    + "->sort(~p->ascending())");
            assertEquals(List.of("10-20-30", "100-200"), texts(joined, "s"));
        }

        @Test
        @DisplayName("a window function's offset or count chosen by an if over literals, or computed: the constant it is")
        void aWindowFunctionsConstantComputed() {
            for (String offset : List.of("if(1 < 2, |2, |1)", "1 + 1")) {
                var lagged = executeRelation(NUMS + "->extend(over(~p, ~o->ascending()), ~prev:{p,w,r|$p->lag($r, "
                        + offset + ").v})->sort([~p->ascending(), ~o->ascending()])");
                assertEquals(java.util.Arrays.asList(null, null, 10, null, null), ints(lagged, "prev"), offset);
            }
            var tiled = executeRelation(NUMS + "->extend(over(~p, ~o->ascending()), ~t:{p,w,r|$p->ntile($r, if(1 < 2, |2, |1))})"
                    + "->sort([~p->ascending(), ~o->ascending()])");
            assertEquals(List.of(1, 1, 2, 1, 2), ints(tiled, "t"));
        }

        /**
         * A query's parameter in a reducer's or a window function's constant place is bound there, on every database
         * (PR #362's audit, M1: H2 reads a separator written {@code CAST(? AS VARCHAR)} when it prepares the statement,
         * before a value is bound, so {@code joinStrings($s)} joined with nothing there; and nit 4: ntile, lead and nth
         * failed in the database until 2026-12-19). A group with a NULL cell joins its other values, as the literal
         * does. Each query written whole, so the parser equivalence corpus reads it.
         */
        @Test
        @DisplayName("a query's parameter in a constant place: bound there, on every database")
        void aQueryParameterInAConstantPlaceIsBoundThere() {
            String joined = """
                    {s: String[1] | #TDS
                        grp, code
                        A, x
                        A, x
                        B, y
                        C, x
                        C,
                        C, z
                    #->groupBy(~[grp], ~[codes: x | $x.code : y | $y->joinStrings($s)])->sort(~grp->ascending())}
                    """;
            assertEquals(List.of("A|x-x", "B|y", "C|x-z"), rows(service(joined, Map.of("s", "-"))));
            String bracketed = """
                    {a: String[1], s: String[1], b: String[1] | #TDS
                        grp, code
                        A, x
                        A, x
                        B, y
                    #->groupBy(~[grp], ~[codes: x | $x.code : y | $y->joinStrings($a, $s, $b)])->sort(~grp->ascending())}
                    """;
            assertEquals(List.of("A|[x-x]", "B|[y]"), rows(service(bracketed, Map.of("a", "[", "s", "-", "b", "]"))));
            String windowed = """
                    {s: String[1] | #TDS
                        grp, code
                        A, x
                        A, x
                        B, y
                    #->extend(over(~grp), ~codes: {p, w, r | $r.code} : y | $y->joinStrings($s))->select(~[grp, codes])
                    ->distinct()->sort(~grp->ascending())}
                    """;
            assertEquals(List.of("A|x-x", "B|y"), rows(service(windowed, Map.of("s", "-"))));
            String only = """
                    {d: Integer[1] | #TDS
                        p, v
                        0, 10
                        0, 20
                        1, 100
                    #->groupBy(~p, ~u: x | $x.v : y | $y->uniqueValueOnly($d))->sort(~p->ascending())}
                    """;
            assertEquals(List.of("0|7", "1|100"), rows(service(only, Map.of("d", 7L))));
            String tiled = """
                    {n: Integer[1] | #TDS
                        p, o, v
                        0, 1, 10
                        0, 2, 20
                        0, 3, 30
                        1, 1, 100
                    #->extend(over(~p, ~o->ascending()), ~t: {p, w, r | $p->ntile($r, $n)})->sort([~p->ascending(), ~o->ascending()])}
                    """;
            assertEquals(List.of("0|1|10|1", "0|2|20|1", "0|3|30|2", "1|1|100|1"), rows(service(tiled, Map.of("n", 2L))));
            String led = """
                    {n: Integer[1] | #TDS
                        p, o, v
                        0, 1, 10
                        0, 2, 20
                        0, 3, 30
                        1, 1, 100
                    #->extend(over(~p, ~o->ascending()), ~nx: {p, w, r | $p->lead($r, $n).v})->sort([~p->ascending(), ~o->ascending()])}
                    """;
            assertEquals(List.of("0|1|10|30", "0|2|20|null", "0|3|30|null", "1|1|100|null"),
                    rows(service(led, Map.of("n", 2L))));
            String nth = """
                    {n: Integer[1] | #TDS
                        p, o, v
                        0, 1, 10
                        0, 2, 20
                        0, 3, 30
                        1, 1, 100
                    #->extend(over(~p, ~o->ascending(), unbounded()->rows(unbounded())), ~nt: {p, w, r | $p->nth($w, $r, $n).v})
                    ->sort([~p->ascending(), ~o->ascending()])}
                    """;
            assertEquals(List.of("0|1|10|20", "0|2|20|20", "0|3|30|20", "1|1|100|null"), rows(service(nth, Map.of("n", 2L))));
        }

        /** A reducer's Boolean argument chooses its SQL aggregate when the query is planned, where no parameter's value
         *  is read and no expression is computed: refused by name (PR #362's audit, nit 4: percentile's two flags; the
         *  parameter's case for variance is LowererLetScopeTest's). Until 2026-12-19 a parameter was dropped and the
         *  aggregate took its default flavor; a flag computed by an if was read as a constant. */
        @Test
        @DisplayName("a reducer's flag given by a query's parameter or computed: refused by name")
        void aFlagThatIsNoLiteralIsRefusedByName() {
            String ascending = """
                    {q: Float[1], asc: Boolean[1] | #TDS
                        p, v
                        0, 10
                        0, 20
                    #->groupBy(~p, ~s: x | $x.v : y | $y->percentile($q, $asc, true))}
                    """;
            String continuous = """
                    {q: Float[1], cont: Boolean[1] | #TDS
                        p, v
                        0, 10
                        0, 20
                    #->groupBy(~p, ~s: x | $x.v : y | $y->percentile($q, true, $cont))}
                    """;
            Map<String, Map<String, ?>> flags = Map.of(ascending, Map.of("q", 0.5, "asc", true),
                    continuous, Map.of("q", 0.5, "cont", true));
            flags.forEach((query, values) -> {
                ModelException refused = assertThrows(ModelException.class, () -> service(query, values), query);
                assertTrue(refused.getMessage().contains("percentile's Boolean argument $")
                        && refused.getMessage().contains("(a query parameter's value is not read there)"), refused.getMessage());
            });
            for (String reduce : List.of("$y->variance(if(1 < 2, |true, |false))", "$y->percentile(0.5, if(1 < 2, |true, |false), true)",
                    "$y->percentile(0.5, true, if(1 < 2, |true, |false))")) {
                ModelException refused = assertThrows(ModelException.class, () -> executeRelation(NUMS
                        + "->groupBy(~p, ~s:x|$x.v:y|" + reduce + ")"), reduce);
                assertTrue(refused.getMessage().contains("chooses its SQL aggregate when the query is planned: write it as"
                        + " true or false (an expression is not computed there)"), refused.getMessage());
            }
        }

        /** A constant's place takes a value that reads no row, or a query's parameter as it is: an expression over the
         *  group's values or over a parameter has no spelling there yet, refused by name. */
        @Test
        @DisplayName("an expression over the rows or over a query's parameter in a constant's place: refused by name")
        void anArgumentThatIsNoConstantIsRefusedByName() {
            ModelException rows = assertThrows(ModelException.class, () -> executeRelation(NUMS
                    + "->groupBy(~p, ~s:x|$x.v->toString():y|$y->joinStrings($y->first()->toOne()))"));
            assertTrue(rows.getMessage().contains("joinStrings's separator is a constant the database takes once"),
                    rows.getMessage());
            String separator = """
                    {s: String[1] | #TDS
                        p, v
                        0, 10
                    #->groupBy(~p, ~j: x | $x.v->toString() : y | $y->joinStrings($s + '-'))}
                    """;
            ModelException computed = assertThrows(ModelException.class, () -> service(separator, Map.of("s", "q")));
            assertTrue(computed.getMessage().contains("joinStrings's separator is a constant the database takes once"),
                    computed.getMessage());
            String offset = """
                    {n: Integer[1] | #TDS
                        p, o, v
                        0, 1, 10
                    #->extend(over(~p, ~o->ascending()), ~pv: {p, w, r | $p->lag($r, $n + 1).v})}
                    """;
            ModelException shifted = assertThrows(ModelException.class, () -> service(offset, Map.of("n", 1L)));
            assertTrue(shifted.getMessage().contains("lag's offset is a constant the database takes once"),
                    shifted.getMessage());
        }

        /** The group's values are read through a reducer over them, bare, made distinct or cast: an expression over them
         *  before the reducer, or the values outside one, has no spelling yet, refused by name (an internal error each
         *  until 2026-12-19). */
        @Test
        @DisplayName("an expression over the group's values before its reducer, or the values outside one: refused by name")
        void anExpressionOverTheValuesIsRefusedByName() {
            for (String reduce : List.of("$y->map(x|$x + 1)->sum()", "$y->take(2)->sum()", "$y->distinct()->cast(@Integer)->plus()")) {
                ModelException refused = assertThrows(ModelException.class, () -> executeRelation(NUMS
                        + "->groupBy(~p, ~s:x|$x.v:y|" + reduce + ")"), reduce);
                assertTrue(refused.getMessage().contains("here they are read by an expression over them"), refused.getMessage());
            }
            ModelException sorted = assertThrows(ModelException.class, () -> executeRelation(NUMS
                    + "->groupBy(~p, ~s:x|$x.v->toString():y|$y->sort()->joinStrings())"));
            assertTrue(sorted.getMessage().contains("an expression over them (sort())"), sorted.getMessage());
            ModelException single = assertThrows(ModelException.class, () -> executeRelation(NUMS
                    + "->filter(r|$r.o == 1)->groupBy(~p, ~s:x|$x.v:y|$y->toOne())"));
            assertTrue(single.getMessage().contains("an expression over them (toOne())"), single.getMessage());
        }
    }

    private static final String STORELESS = StorelessRuntime.with("", com.legend.database.Databases.PLATFORM);

    /** {@code query}, a function of the query's parameters, run with {@code values} on the lane's database. */
    private static Lean.Result service(String query, Map<String, ?> values) {
        return Lean.service(STORELESS, query.strip(), StorelessRuntime.RUNTIME, values);
    }

    /** A relation's rows, each its cells joined by "|". */
    private static List<String> rows(Lean.Result r) {
        return r.rows().stream().map(row -> String.join("|", row.stream().map(String::valueOf).toList())).toList();
    }
}
