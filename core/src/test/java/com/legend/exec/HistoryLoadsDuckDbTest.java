// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.error.DataError;
import com.legend.model.ConnectionDefinition.DatabaseType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link HistoryLoads} on a DuckDB file. */
class HistoryLoadsDuckDbTest extends HistoryLoads {

    private int databases;

    @Override
    DatabaseType type() {
        return DatabaseType.DuckDB;
    }

    @Override
    Db database() {
        return new Db("type: DuckDB; specification: DuckDB { path: '" + dir.resolve("history-" + ++databases + ".duckdb")
                .toString().replace('\\', '/') + "'; }; auth: Test;", null);
    }

    @Override
    void landed(int loads) {
        assertTrue(loads >= 1, "one of them at least");
    }

    @Override
    boolean readsPastAByteOrderMark() {
        return true;
    }

    @Override
    boolean keepsADocumentsText() {
        return true;
    }

    @Override
    boolean takesALooseDocument() {
        return true;
    }

    @Test
    void itsReaderTakesTheReadersOwn() throws Exception {
        for (var file : READERS_OWN.entrySet()) {
            assertEquals(file.getValue(), readersOwn(file.getKey()), file.getKey());
        }
    }

    /** A document read of a JSON file is kept as its file writes it, without the spaces between its parts. Its JSON
     *  functions would write a number again as a double does, so a line's texts and numbers are tagged before they
     *  read it: a number keeps its digits, and no text of the file is taken for a tag, whatever it holds. */
    @Test
    void aDocumentOfAJsonFileIsKeptAsItsFileWritesIt() throws Exception {
        List<String> documents = List.of(
                "{\"y\":12345678901234567.89,\"z\":1.10,\"w\":[0.30000000000000004,1e3,\"1.50\",-0.0,1E+2]}",
                "1.10", "-5", "true", "\"\"", "\"s\"", "\"n\"", "\"n1.5\"", "\"name\"", "\"say \\\"no\\\" 12 \\\\\"",
                "\"\\u0001\\u0002true\"", "[\"\\u0001\\u00025\"]", "{\"a\":\"say \\\"\\u0001\\u0002hi\"}",
                "\"\\u0002\\u0003\\u0004\"", "[1,2.50,{\"k 1.5\":\"v\",\"n\":null,\"s\":true,\"\":\"\"}]",
                "{\"a\":[1.10,{\"b\":[2.20,{\"c\":3.30}]}]}", "[1.0,\"s1.0\",\"n1.0\"]", "{\"x\":1,\"x\":2.50}");
        StringBuilder file = new StringBuilder();
        for (int i = 0; i < documents.size(); i++) {
            file.append("{\"ID\": ").append(i).append(", \"DOC\": ").append(documents.get(i)).append(" }\n");
        }
        Project p = new Project(database(), "t::Documents", "JSON", "[ DOCUMENTS( ID: BigInt[1], DOC: Variant ); ]");
        p.load(null, "DOCUMENTS", file.toString());
        assertEquals(documents, p.rows("SELECT CAST(doc AS VARCHAR) FROM documents ORDER BY id"));
    }

    /** Its JSON functions read a comma after an object's last member, and its reader of text leaves a byte-order mark
     *  out; any other line that is no JSON object is refused by the file's name, and one with a name twice, of which
     *  its JSON functions would read the first. They are asked the line's own names: one twice inside a member is as
     *  its file writes it. */
    @Test
    void itsReaderTakesSomeOfTheJsonReadersOwn() throws Exception {
        for (var file : JSON_READERS_OWN.entrySet()) {
            if (file.getKey().contains(",}") || file.getKey().startsWith("\uFEFF")) {
                assertEquals(file.getValue(), jsonReadersOwn(file.getKey()), file.getKey());
            } else {
                String said = String.valueOf(assertThrows(DataError.class, () -> jsonReadersOwn(file.getKey()), file.getKey())
                        .getMessage());
                assertTrue(said.startsWith("the file 'T-") && said.contains(": one of its lines is not one JSON object"), said);
            }
        }
        for (String file : JSON_NAMES_TWICE) {
            String said = String.valueOf(assertThrows(DataError.class, () -> jsonReadersOwn(file), file).getMessage());
            assertTrue(said.startsWith("the file 'T-") && said.contains(": one of its lines is not one JSON object, or has a"
                    + " name twice"), said);
        }
        assertEquals(List.of("a,1"), jsonReadersOwn(JSON_NAME_TWICE_WITHIN));
        assertEquals(List.of("a,10000000000000000"), jsonReadersOwn(JSON_EXPONENT));
        // it reads a whole number's column by nineteen digits past the point, and as a double
        assertEquals(List.of("a,1"), jsonReadersOwn(JSON_FRACTION));
        assertEquals(List.of("a,1"), jsonReadersOwn(JSON_FRACTION_WITH_EXPONENT));
        for (String file : JSON_TINY) {
            assertEquals(List.of("a,0"), jsonReadersOwn(file), file);
        }
        // a decimal is read by its digits, however it is written
        for (var file : JSON_DECIMALS_NO_DOUBLE_KEEPS.entrySet()) {
            assertEquals(List.of(file.getValue()), jsonDecimals(file.getKey()), file.getKey());
        }
        assertEquals(1, jsonReadersOwn(JSON_NOTHING_IN_A_TEXT).size());
    }

    /** A read that tells a class's rows apart is made where its key is known to: a mapping that makes its rows one for
     *  each value of the key's columns (a distinct, a grouping) answers as it did, and so does a store substituted for
     *  one it includes. A filter through an inner join and a union of sets are not known to, and are refused by name;
     *  their other reads answer. */
    @Test
    void aReadIsMadeWhereItsKeyIsKnownToTellTheRowsApart() throws Exception {
        String ordered = TOTALS + "->sort(~id->ascending())";
        for (String key : List.of(" pk=[ ID ]", "")) {
            Project distinct = itemsOf(key, "", PLAIN.replace("~mainTable", "~distinct ~mainTable"));
            assertEquals(List.of("id,n", "1,30", "2,5"), distinct.query(ordered, "t::OnKept"), "a distinct" + key);
            // rows distinct in more than the key: two of one key where they differ in the rest
            Project wider = itemsOf(key, "", NAMED.replace("~mainTable", "~distinct ~mainTable"));
            refusedToTellApart("a distinct of more than the key" + key, wider);
            assertEquals(List.of("id,n", "1,30", "2,5"), wider.query(SUMS, "t::OnKept"));
            Project inner = itemsOf(key, "Filter Some(IX.QTY > 0)", PLAIN.replace("~mainTable",
                    "~filter [t::Store] (INNER) @Items | [t::Store] Some ~mainTable"));
            refusedToTellApart("an inner join's filter" + key, inner);
            assertEquals(List.of("id,n", "1,30", "1,30", "1,30", "1,30", "2,5"), inner.query(SUMS, "t::OnKept"));
            Project union = itemsOf(key, "Filter Low(TN.ID < 2) Filter High(TN.ID >= 2)", """
                    *t::P: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
                      t::P[a]: Relational { ~filter [t::Store] Low ~mainTable [t::Store] TN id: TN.ID, items: [t::Store] @Items }
                      t::P[b]: Relational { ~filter [t::Store] High ~mainTable [t::Store] TN id: TN.ID, items: [t::Store] @Items }
                    """);
            refusedToTellApart("a union" + key, union);
            assertEquals(List.of("id,n", "1,30", "1,30", "2,5"), union.query(SUMS, "t::OnKept"));
        }
        // a total through a chain of joins reads each object again, whatever it totals
        String chained = PLAIN.replace("[t::Store] @Items }", "[t::Store] @Items > @Same }");
        String same = "Join Same(IX.IID = {target}.IID)";
        assertEquals(List.of("id,n", "1,30", "1,30", "2,5"), itemsOf(" pk=[ ID ]", same, chained).query(SUMS, "t::OnKept"));
        Project noKey = itemsOf("", same, chained);
        String said = refused("a total through a chain of joins", () -> noKey.query(SUMS, "t::OnKept"));
        assertTrue(said.contains("The dataset declares no key: declare it"), said);
        String grouped = PLAIN.replace("~mainTable", "~groupBy([t::Store] TN.ID) ~mainTable");
        assertEquals(List.of("id,n", "1,30", "2,5"), itemsOf("", "", grouped).query(ordered, "t::OnKept"));
        refusedToTellApart("a grouping that leaves the key's column out of its rows", itemsOf(" pk=[ ID ]", "", grouped));
        assertEquals(List.of("id,n", "1,30", "1,30", "2,5"), itemsOf(" pk=[ ID ]", "", PLAIN).query(ordered, "t::OnOther"),
                "through a store substituted for one it includes");
        Project keyless = itemsOf("", "", PLAIN);
        assertTrue(refused("the same, with no key", () -> keyless.query(TOTALS, "t::OnOther")).contains("The dataset"
                + " declares no key: declare it (pk=[ ... ])"));
        // what a person writes of the dataset shows no batch, in a mapping's function as in a query
        assertEquals(List.of("id", "1", "2"), itemsOf(" pk=[ ID ]", "", "t::P: Relation { ~func"
                + " t::distinctRows__Relation_1_ id: ID }").query("|t::P.all()->project(~[id: x|$x.id])->sort(~id->ascending())",
                        "t::OnKept"));
    }

    /** Its reader of Parquet files takes two columns whose names differ only in their case for one name, and gives the
     *  second another: a file whose column of the dataset's name comes second has not that column, to it. */
    @Test
    void aParquetColumnNamedInAnotherCaseBeforeItsDatasetsHidesIt() throws Exception {
        String said = refused("a name in another case, first", this::aColumnsNameInAnotherCaseBeforeIt);
        assertTrue(said.contains("the file 'other-case-before.parquet' has no column ID that holds a text, which the model"
                + " declares"), said);
    }

    /** Its reader of Parquet files gives the second of two columns of one name another name. So a file with a column of
     *  its dataset's name twice is asked of its own names, and refused by its name and the column's; and a dataset's
     *  column that is in the file only as the reader's name for another is one the file has not. */
    @Test
    void aParquetColumnsNameTwiceIsRefused() throws Exception {
        String said = refused("a name twice", () -> aColumnsNameTwice(database(), 0, "Parquet", "twice"));
        assertTrue(said.contains("the file 'twice.parquet' has two columns named N"), said);
        // the second of the two a structure's
        said = refused("a name twice", () -> aColumnsNameTwice(database(), 1, "Parquet", "twice-nested"));
        assertTrue(said.contains("the file 'twice-nested.parquet' has two columns named N"), said);
        said = refused("a name its reader gives", this::aColumnNamedAsAReaderNamesAnother);
        assertTrue(said.contains("the file 'renamed.parquet' has no column n_1 that holds a whole number, which the model"
                + " declares"), said);
    }

    /** {@code p}'s class is refused, in one wording, each read that tells its rows apart: a total that reads its parent,
     *  an object's identity, the reference a graph fetch gives it, and what a reference finds. */
    private static void refusedToTellApart(String what, Project p) {
        String set = com.legend.model.SetId.defaultFor("t::P");
        String reference = com.legend.model.AsorRef.ref("t::M", set, set, "t::Kept", "{\"pk$_0\":1}");
        for (String asked : List.of(TOTALS, IDENTITIES, REFERENCES, SUMS.replace(".all()", ".all()" + FOUND.replace("%s",
                reference)))) {
            String said = refused(what + ": " + asked, () -> p.query(asked, "t::OnKept"));
            assertTrue(said.contains(UNKNOWN), what + ": " + said);
        }
    }
}
