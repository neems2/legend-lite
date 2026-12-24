// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.result.ArrowWriter;
import com.legend.result.Batch;
import com.legend.result.JsonRowsWriter;
import com.legend.result.ResultSink;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * ONE QUERY, ONE ANSWER, WHICHEVER DATABASE GIVES IT. Each driver has an Arrow of its own: an integer as an int64 or as a
 * decimal of 38 digits, a timestamp in micro- or nanoseconds, a text with offsets of 32 bits or 64. Here one set of rows,
 * each database's literals its own and its columns the types it would hold them in, is asked one set of queries, each
 * planned by lite for that database, and what reaches a writer is held to the one answer written beside the query: the
 * columns with the unit of each timestamp and the kind of its cells, which settle the fields of the Arrow stream lite
 * writes, the rows, and what that stream refuses.
 *
 * <p>Each database's own test asks it, since each has its own driver, server or account. None is another's measure. An
 * answer a database gives otherwise is in {@link On#otherwise}, by its query, with what it gives; it fails when that
 * changes too.
 */
final class SameOnEveryDatabase {

    private SameOnEveryDatabase() {
    }

    /** A database asked: its connection as a model declares it, the types it holds the rows' columns in (by the model's
     *  word), and what it answers otherwise. */
    record On(String connection, Map<String, String> types, Map<String, String> otherwise) { }

    private static final List<String> COLUMNS = List.of("ID INTEGER NOT NULL", "G VARCHAR(20) NOT NULL", "BIG BIGINT",
            "AMOUNT DECIMAL(18,3)", "WIDE DECIMAL(38,10)", "RATE DECIMAL(10,2)", "PRICE DOUBLE", "NAME VARCHAR(20)",
            "LIVE BIT", "DAY DATE", "AT TIMESTAMP");

    /** The rows, each cell by the text every database casts to the column's type; none where null. */
    private static final String[][] ROWS = {
            {"1", "a", "9223372036854775807", "1234.567", "9999999999999999999999999999.9999999999", "0.01", "0.1",
                    "n1", "true", "2024-02-29", "2024-02-29 12:34:56.123456"},
            {"2", "a", "-9223372036854775808", "-0.001", "-0.0000000001", "-12.50", "-1e300", "é😀", "false",
                    "1890-01-01", "1969-12-31 23:59:59.999999"},
            {"3", "b", "0", "0.000", "0", "2.00", "0", "", "false", "0001-01-01", "0001-01-01 00:00:00.000001"},
            {"4", "c", null, null, null, null, null, null, null, null, null},
            {"5", "b", "42", "1.500", "1.5", "2.50", "0.0000001", "a\"b,c", "true", "9999-12-31",
                    "9999-12-31 23:59:59.999999"},
            {"6", "b", "7", "2.250", "3.3333333333", "4.00", "2.5", "n1", "true", "2024-01-31", "2024-01-31 00:00:00"}};

    private static final String ALL = "->select(~[ID, BIG, AMOUNT, WIDE, RATE, PRICE, NAME, LIVE, DAY, AT])";

    /** A whole number past its column's SQL type, as Pure has none: what each database says is {@link On#otherwise}'s. */
    static final String PAST_ITS_TYPE = "->select(~[ID])->extend(~TIMES: r|$r.ID * 1000000007)->sort(~ID->ascending())";

    /** A sum of BIGINTs past 64 bits. */
    static final String PAST_A_LONG = "->filter(r|$r.ID != 2)->extend(~K: r|'k')->groupBy(~[K], ~S: x|$x.BIG: y|$y->sum())";

    /** An average no decimal holds whole: a database whose average is a decimal says as many digits as its type has. */
    static final String AVERAGE = "->groupBy(~[G], ~[N: x|$x.ID: y|$y->count(), S: x|$x.ID: y|$y->sum(),"
            + " A: x|$x.ID: y|$y->average()])->sort(~G->ascending())";

    /** {@link #AVERAGE}'s answer with the average of three written {@code said}. */
    static String averaged(String said) {
        return String.valueOf(ANSWERS.get(AVERAGE)).replace("4.666666666666667", said);
    }

    /** A Float of 301 digits as text. */
    static final String LONG_FLOAT = "->filter(r|$r.ID == 2)->select(~[ID, PRICE])"
            + "->extend(~T: r|$r.PRICE->toOne()->toString())";

    /** A value of each kind written in the query. */
    static final String LITERALS = "->filter(r|$r.ID == 1)->select(~[ID])->extend(~[I: r|1, D: r|1.50D, F: r|0.5,"
            + " T: r|'x', B: r|true, DAY: r|%2024-01-02, AT: r|%2024-01-02T03:04:05.123456])";

    /** A time of day. */
    static final String TIME = "->filter(r|$r.ID == 1)->select(~[ID])->extend(~T: r|%10:30:00.123)";

    /** A JSON document: PostgreSQL's {@code jsonb} keeps its keys in an order of its own. */
    static final String DOCUMENT = "|'{\"b\": 1, \"a\": [1, 2.50, null, \"x\"]}'->fromJson()";

    /** A date-time as a variant, whose text is the database's. */
    static final String WHEN = "->filter(r|$r.ID == 1)->select(~[ID, AT])"
            + "->extend(~V: r|$r.AT->toOne()->toVariant())->select(~[ID, V])";

    /** A map. */
    static final String MAP = "->filter(r|$r.ID == 1)->select(~[ID])->extend(~M: r|newMap([pair('a', $r.ID)]))";

    /** A whole number or a Float: the column's type is the one the database computes a Float literal in (the register's S20). */
    static final String WHOLE_OR_FLOAT = "->filter(r|$r.ID->in([1, 2]))->select(~[ID])->extend(~N: r|if($r.ID == 1, |1, |2.5))"
            + "->sort(~ID->ascending())";

    /** Each query, of the table or (from its {@code |}) of none, and its answer. */
    static final Map<String, String> ANSWERS = answers();

    private static Map<String, String> answers() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(ALL + "->sort(~ID->ascending())",
                "ID Integer BIGINT Long, BIG Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, WIDE Decim"
                + "al DECIMAL(38,10) BigDecimal, RATE Decimal DECIMAL(10,2) BigDecimal, PRICE Float DOUBLE Double, NAME"
                + " String VARCHAR String, LIVE Boolean BOOLEAN Boolean, DAY StrictDate DATE StrictDate, AT DateTime TI"
                + "MESTAMP MICROSECOND DateWithSubsecond [{\"ID\":1,\"BIG\":9223372036854775807,\"AMOUNT\":1234.567,\"W"
                + "IDE\":9999999999999999999999999999.9999999999,\"RATE\":0.01,\"PRICE\":0.1,\"NAME\":\"n1\",\"LIVE\":t"
                + "rue,\"DAY\":\"2024-02-29\",\"AT\":\"2024-02-29T12:34:56.123456000Z\"},{\"ID\":2,\"BIG\":-92233720368"
                + "54775808,\"AMOUNT\":-0.001,\"WIDE\":-0.0000000001,\"RATE\":-12.50,\"PRICE\":-10000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "000000000000000000000000000000000000000000000000000000000000000000000000000000.0,\"NAME\":\"é😀\",\"L"
                + "IVE\":false,\"DAY\":\"1890-01-01\",\"AT\":\"1969-12-31T23:59:59.999999000Z\"},{\"ID\":3,\"BIG\":0,\""
                + "AMOUNT\":0.000,\"WIDE\":0.0000000000,\"RATE\":2.00,\"PRICE\":0.0,\"NAME\":\"\",\"LIVE\":false,\"DAY\""
                + ":\"1-01-01\",\"AT\":\"1-01-01T00:00:00.000001000Z\"},{\"ID\":4,\"BIG\":null,\"AMOUNT\":null,\"WIDE\""
                + ":null,\"RATE\":null,\"PRICE\":null,\"NAME\":null,\"LIVE\":null,\"DAY\":null,\"AT\":null},{\"ID\":5,\""
                + "BIG\":42,\"AMOUNT\":1.500,\"WIDE\":1.5000000000,\"RATE\":2.50,\"PRICE\":0.0000001,\"NAME\":\"a\\\"b,"
                + "c\",\"LIVE\":true,\"DAY\":\"9999-12-31\",\"AT\":\"9999-12-31T23:59:59.999999000Z\"},{\"ID\":6,\"BIG\""
                + ":7,\"AMOUNT\":2.250,\"WIDE\":3.3333333333,\"RATE\":4.00,\"PRICE\":2.5,\"NAME\":\"n1\",\"LIVE\":true,"
                + "\"DAY\":\"2024-01-31\",\"AT\":\"2024-01-31T00:00:00.000000000Z\"}]");
        m.put("->filter(r|$r.ID > 99)" + ALL + "->sort(~ID->ascending())",
                "ID Integer BIGINT , BIG Integer BIGINT , AMOUNT Decimal DECIMAL(18,3) , WIDE Decimal DECIMAL(38,10) "
                + ", RATE Decimal DECIMAL(10,2) , PRICE Float DOUBLE , NAME String VARCHAR , LIVE Boolean BOOLEAN , DAY"
                + " StrictDate DATE , AT DateTime TIMESTAMP MICROSECOND  []");
        m.put("->filter(r|$r.ID == 4)" + ALL,
                "ID Integer BIGINT Long, BIG Integer BIGINT , AMOUNT Decimal DECIMAL(18,3) , WIDE Decimal DECIMAL(38,"
                + "10) , RATE Decimal DECIMAL(10,2) , PRICE Float DOUBLE , NAME String VARCHAR , LIVE Boolean BOOLEAN ,"
                + " DAY StrictDate DATE , AT DateTime TIMESTAMP MICROSECOND  [{\"ID\":4,\"BIG\":null,\"AMOUNT\":null,\""
                + "WIDE\":null,\"RATE\":null,\"PRICE\":null,\"NAME\":null,\"LIVE\":null,\"DAY\":null,\"AT\":null}]");
        m.put("->select(~[ID])->extend(~[ADD: r|$r.ID + 1, TIMES: r|$r.ID * 1000, OVER: r|$r.ID / 4, MOD: r|$r.ID->"
                + "mod(4), REM: r|$r.ID->rem(4), POW: r|$r.ID->pow(2)])->sort(~ID->ascending())",
                "ID Integer BIGINT Long, ADD Integer BIGINT Long, TIMES Integer BIGINT Long, OVER Float DOUBLE Double"
                + ", MOD Integer BIGINT Long, REM Number BIGINT Long, POW Number DOUBLE Double [{\"ID\":1,\"ADD\":2,\"T"
                + "IMES\":1000,\"OVER\":0.25,\"MOD\":1,\"REM\":1,\"POW\":1.0},{\"ID\":2,\"ADD\":3,\"TIMES\":2000,\"OVER"
                + "\":0.5,\"MOD\":2,\"REM\":2,\"POW\":4.0},{\"ID\":3,\"ADD\":4,\"TIMES\":3000,\"OVER\":0.75,\"MOD\":3,\""
                + "REM\":3,\"POW\":9.0},{\"ID\":4,\"ADD\":5,\"TIMES\":4000,\"OVER\":1.0,\"MOD\":0,\"REM\":0,\"POW\":16."
                + "0},{\"ID\":5,\"ADD\":6,\"TIMES\":5000,\"OVER\":1.25,\"MOD\":1,\"REM\":1,\"POW\":25.0},{\"ID\":6,\"AD"
                + "D\":7,\"TIMES\":6000,\"OVER\":1.5,\"MOD\":2,\"REM\":2,\"POW\":36.0}]");
        m.put(PAST_ITS_TYPE,
                "ID Integer BIGINT Long, TIMES Integer BIGINT Long [{\"ID\":1,\"TIMES\":1000000007},{\"ID\":2,\"TIMES"
                + "\":2000000014},{\"ID\":3,\"TIMES\":3000000021},{\"ID\":4,\"TIMES\":4000000028},{\"ID\":5,\"TIMES\":5"
                + "000000035},{\"ID\":6,\"TIMES\":6000000042}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT, RATE])->extend(~[ADD: r|$r.AMOUNT->toOne() + $r.RATE->t"
                + "oOne(), LESS: r|$r.AMOUNT->toOne() - $r.RATE->toOne(), TIMES: r|$r.AMOUNT->toOne() * $r.RATE->toOne("
                + ")])->sort(~ID->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, RATE Decimal DECIMAL(10,2) BigDecim"
                + "al, ADD Decimal DECIMAL(18,3) BigDecimal, LESS Decimal DECIMAL(18,3) BigDecimal, TIMES Decimal DECIM"
                + "AL(18,5) BigDecimal [{\"ID\":1,\"AMOUNT\":1234.567,\"RATE\":0.01,\"ADD\":1234.577,\"LESS\":1234.557,"
                + "\"TIMES\":12.34567},{\"ID\":2,\"AMOUNT\":-0.001,\"RATE\":-12.50,\"ADD\":-12.501,\"LESS\":12.499,\"TI"
                + "MES\":0.01250},{\"ID\":3,\"AMOUNT\":0.000,\"RATE\":2.00,\"ADD\":2.000,\"LESS\":-2.000,\"TIMES\":0.00"
                + "000},{\"ID\":5,\"AMOUNT\":1.500,\"RATE\":2.50,\"ADD\":4.000,\"LESS\":-1.000,\"TIMES\":3.75000},{\"ID"
                + "\":6,\"AMOUNT\":2.250,\"RATE\":4.00,\"ADD\":6.250,\"LESS\":-1.750,\"TIMES\":9.00000}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT, RATE])->extend(~V: r|$r.AMOUNT->toOne() / $r.RATE->toOn"
                + "e())->sort(~ID->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, RATE Decimal DECIMAL(10,2) BigDecim"
                + "al, V Float DOUBLE Double [{\"ID\":1,\"AMOUNT\":1234.567,\"RATE\":0.01,\"V\":123456.7},{\"ID\":2,\"A"
                + "MOUNT\":-0.001,\"RATE\":-12.50,\"V\":0.00008},{\"ID\":3,\"AMOUNT\":0.000,\"RATE\":2.00,\"V\":0.0},{\""
                + "ID\":5,\"AMOUNT\":1.500,\"RATE\":2.50,\"V\":0.6},{\"ID\":6,\"AMOUNT\":2.250,\"RATE\":4.00,\"V\":0.56"
                + "25}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT])->extend(~V: r|$r.AMOUNT->toOne() * 2)->sort(~ID->ascen"
                + "ding())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, V Decimal DECIMAL(37,3) BigDecimal "
                + "[{\"ID\":1,\"AMOUNT\":1234.567,\"V\":2469.134},{\"ID\":2,\"AMOUNT\":-0.001,\"V\":-0.002},{\"ID\":3,\""
                + "AMOUNT\":0.000,\"V\":0.000},{\"ID\":5,\"AMOUNT\":1.500,\"V\":3.000},{\"ID\":6,\"AMOUNT\":2.250,\"V\""
                + ":4.500}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT])->extend(~V: r|$r.AMOUNT->toOne()->round(1))->sort(~ID-"
                + ">ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, V Decimal DECIMAL(38,1) BigDecimal "
                + "[{\"ID\":1,\"AMOUNT\":1234.567,\"V\":1234.6},{\"ID\":2,\"AMOUNT\":-0.001,\"V\":0.0},{\"ID\":3,\"AMOU"
                + "NT\":0.000,\"V\":0.0},{\"ID\":5,\"AMOUNT\":1.500,\"V\":1.5},{\"ID\":6,\"AMOUNT\":2.250,\"V\":2.2}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, WIDE])->extend(~V: r|$r.WIDE->toOne()->abs())->sort(~ID->ascend"
                + "ing())",
                "ID Integer BIGINT Long, WIDE Decimal DECIMAL(38,10) BigDecimal, V Decimal DECIMAL(38,10) BigDecimal "
                + "[{\"ID\":1,\"WIDE\":9999999999999999999999999999.9999999999,\"V\":9999999999999999999999999999.99999"
                + "99999},{\"ID\":2,\"WIDE\":-0.0000000001,\"V\":0.0000000001},{\"ID\":3,\"WIDE\":0.0000000000,\"V\":0."
                + "0000000000},{\"ID\":5,\"WIDE\":1.5000000000,\"V\":1.5000000000},{\"ID\":6,\"WIDE\":3.3333333333,\"V\""
                + ":3.3333333333}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT, PRICE])->extend(~V: r|$r.AMOUNT->toOne() * $r.PRICE->to"
                + "One())->sort(~ID->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, PRICE Float DOUBLE Double, V Decima"
                + "l DOUBLE Double [{\"ID\":1,\"AMOUNT\":1234.567,\"PRICE\":0.1,\"V\":123.45670000000001},{\"ID\":2,\"A"
                + "MOUNT\":-0.001,\"PRICE\":-10000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "000000000000000000000000000.0,\"V\":1000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000.0},{\"ID\":3,\"AMOUNT\":0.000,\"PRICE\":0.0,\"V\":0.0},{\"ID\":5,"
                + "\"AMOUNT\":1.500,\"PRICE\":0.0000001,\"V\":0.00000015},{\"ID\":6,\"AMOUNT\":2.250,\"PRICE\":2.5,\"V\""
                + ":5.625}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, PRICE])->extend(~[TWICE: r|$r.PRICE->toOne() * 2.0, ROOT: r|$r."
                + "PRICE->toOne()->abs()->sqrt()])->sort(~ID->ascending())",
                "ID Integer BIGINT Long, PRICE Float DOUBLE Double, TWICE Float DOUBLE Double, ROOT Float DOUBLE Doub"
                + "le [{\"ID\":1,\"PRICE\":0.1,\"TWICE\":0.2,\"ROOT\":0.31622776601683794},{\"ID\":2,\"PRICE\":-1000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000.0,\"T"
                + "WICE\":-20000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "000000000.0,\"ROOT\":1000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "000000000000000000000000000000000000000000000000000000000000000000000000.0},{\"ID\":3,\"PRICE\":0.0,"
                + "\"TWICE\":0.0,\"ROOT\":0.0},{\"ID\":5,\"PRICE\":0.0000001,\"TWICE\":0.0000002,\"ROOT\":0.00031622776"
                + "601683794},{\"ID\":6,\"PRICE\":2.5,\"TWICE\":5.0,\"ROOT\":1.5811388300841898}]");
        m.put(AVERAGE,
                "G String VARCHAR String, N Integer BIGINT Long, S Integer HUGEINT Long, A Float DOUBLE Double [{\"G\""
                + ":\"a\",\"N\":2,\"S\":3,\"A\":1.5},{\"G\":\"b\",\"N\":3,\"S\":14,\"A\":4.666666666666667},{\"G\":\"c\""
                + ",\"N\":1,\"S\":4,\"A\":4.0}]");
        m.put("->groupBy(~[G], ~[S: x|$x.AMOUNT: y|$y->sum(), A: x|$x.AMOUNT: y|$y->average(), X: x|$x.AMOUNT: y|$y"
                + "->max()])->sort(~G->ascending())",
                "G String VARCHAR String, S Decimal DECIMAL(38,3) BigDecimal, A Float DOUBLE Double, X Number DECIMAL"
                + "(18,3) BigDecimal [{\"G\":\"a\",\"S\":1234.566,\"A\":617.283,\"X\":1234.567},{\"G\":\"b\",\"S\":3.75"
                + "0,\"A\":1.25,\"X\":2.250},{\"G\":\"c\",\"S\":null,\"A\":null,\"X\":null}]");
        m.put("->filter(r|$r.ID->in([3, 4, 6]))->groupBy(~[G], ~[S: x|$x.PRICE: y|$y->sum(), A: x|$x.PRICE: y|$y->a"
                + "verage()])->sort(~G->ascending())",
                "G String VARCHAR String, S Float DOUBLE Double, A Float DOUBLE Double [{\"G\":\"b\",\"S\":2.5,\"A\":"
                + "1.25},{\"G\":\"c\",\"S\":null,\"A\":null}]");
        m.put("->groupBy(~[G], ~[S: x|$x.BIG: y|$y->sum()])->sort(~G->ascending())",
                "G String VARCHAR String, S Integer HUGEINT Long [{\"G\":\"a\",\"S\":-1},{\"G\":\"b\",\"S\":49},{\"G\""
                + ":\"c\",\"S\":null}]");
        m.put(PAST_A_LONG,
                "K String VARCHAR String, S Integer HUGEINT BigInteger [{\"K\":\"k\",\"S\":9223372036854775856}]");
        m.put("->groupBy(~[G], ~[X: x|$x.AT: y|$y->max(), M: x|$x.DAY: y|$y->min()])->sort(~G->ascending())",
                "G String VARCHAR String, X DateTime TIMESTAMP MICROSECOND DateWithSubsecond, M StrictDate DATE Stric"
                + "tDate [{\"G\":\"a\",\"X\":\"2024-02-29T12:34:56.123456000Z\",\"M\":\"1890-01-01\"},{\"G\":\"b\",\"X\""
                + ":\"9999-12-31T23:59:59.999999000Z\",\"M\":\"1-01-01\"},{\"G\":\"c\",\"X\":null,\"M\":null}]");
        m.put("->filter(r|$r.ID->in([1, 6]))->extend(~K: r|'k')->groupBy(~[K], ~J: x|$x.NAME->toOne(): y|$y->joinSt"
                + "rings('|'))",
                "K String VARCHAR String, J String VARCHAR String [{\"K\":\"k\",\"J\":\"n1|n1\"}]");
        m.put("->filter(r|$r.ID->in([1, 2, 6]))->select(~[ID, DAY, AT])->extend(~[LATER: r|$r.AT->toOne()->adjust(3"
                + ", DurationUnit.DAYS), NEXT: r|$r.DAY->toOne()->adjust(1, DurationUnit.MONTHS)])->sort(~ID->ascending"
                + "())",
                "ID Integer BIGINT Long, DAY StrictDate DATE StrictDate, AT DateTime TIMESTAMP MICROSECOND DateWithSu"
                + "bsecond, LATER Date TIMESTAMP MICROSECOND DateWithSubsecond, NEXT Date DATE StrictDate [{\"ID\":1,\""
                + "DAY\":\"2024-02-29\",\"AT\":\"2024-02-29T12:34:56.123456000Z\",\"LATER\":\"2024-03-03T12:34:56.12345"
                + "6000Z\",\"NEXT\":\"2024-03-29\"},{\"ID\":2,\"DAY\":\"1890-01-01\",\"AT\":\"1969-12-31T23:59:59.99999"
                + "9000Z\",\"LATER\":\"1970-01-03T23:59:59.999999000Z\",\"NEXT\":\"1890-02-01\"},{\"ID\":6,\"DAY\":\"20"
                + "24-01-31\",\"AT\":\"2024-01-31T00:00:00.000000000Z\",\"LATER\":\"2024-02-03T00:00:00.000000000Z\",\""
                + "NEXT\":\"2024-02-29\"}]");
        m.put("->filter(r|$r.ID->in([1, 2, 6]))->select(~[ID, DAY, AT])->extend(~[Y: r|$r.DAY->toOne()->year(), M: "
                + "r|$r.DAY->toOne()->monthNumber(), H: r|$r.AT->toOne()->hour(), D: r|$r.DAY->toOne()->dateDiff(%2024-"
                + "03-01, DurationUnit.DAYS)])->sort(~ID->ascending())",
                "ID Integer BIGINT Long, DAY StrictDate DATE StrictDate, AT DateTime TIMESTAMP MICROSECOND DateWithSu"
                + "bsecond, Y Integer BIGINT Long, M Integer BIGINT Long, H Integer BIGINT Long, D Integer BIGINT Long "
                + "[{\"ID\":1,\"DAY\":\"2024-02-29\",\"AT\":\"2024-02-29T12:34:56.123456000Z\",\"Y\":2024,\"M\":2,\"H\""
                + ":12,\"D\":1},{\"ID\":2,\"DAY\":\"1890-01-01\",\"AT\":\"1969-12-31T23:59:59.999999000Z\",\"Y\":1890,\""
                + "M\":1,\"H\":23,\"D\":49002},{\"ID\":6,\"DAY\":\"2024-01-31\",\"AT\":\"2024-01-31T00:00:00.000000000Z"
                + "\",\"Y\":2024,\"M\":1,\"H\":0,\"D\":30}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, NAME])->extend(~[L: r|$r.NAME->toOne()->length(), P: r|$r.NAME-"
                + ">toOne() + '!'])->sort(~ID->ascending())",
                "ID Integer BIGINT Long, NAME String VARCHAR String, L Integer BIGINT Long, P String VARCHAR String ["
                + "{\"ID\":1,\"NAME\":\"n1\",\"L\":2,\"P\":\"n1!\"},{\"ID\":2,\"NAME\":\"é😀\",\"L\":2,\"P\":\"é😀!\"},{\""
                + "ID\":3,\"NAME\":\"\",\"L\":0,\"P\":\"!\"},{\"ID\":5,\"NAME\":\"a\\\"b,c\",\"L\":5,\"P\":\"a\\\"b,c!\""
                + "},{\"ID\":6,\"NAME\":\"n1\",\"L\":2,\"P\":\"n1!\"}]");
        m.put("->filter(r|$r.ID->in([1, 3, 5]))->select(~[ID, NAME])->extend(~U: r|$r.NAME->toOne()->toUpper())->so"
                + "rt(~ID->ascending())",
                "ID Integer BIGINT Long, NAME String VARCHAR String, U String VARCHAR String [{\"ID\":1,\"NAME\":\"n1"
                + "\",\"U\":\"N1\"},{\"ID\":3,\"NAME\":\"\",\"U\":\"\"},{\"ID\":5,\"NAME\":\"a\\\"b,c\",\"U\":\"A\\\"B,"
                + "C\"}]");
        m.put("->select(~[ID])->extend(~T: r|$r.ID->toString())->sort(~ID->ascending())",
                "ID Integer BIGINT Long, T String VARCHAR String [{\"ID\":1,\"T\":\"1\"},{\"ID\":2,\"T\":\"2\"},{\"ID"
                + "\":3,\"T\":\"3\"},{\"ID\":4,\"T\":\"4\"},{\"ID\":5,\"T\":\"5\"},{\"ID\":6,\"T\":\"6\"}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AMOUNT])->extend(~T: r|$r.AMOUNT->toOne()->toString())->sort(~I"
                + "D->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, T String VARCHAR String [{\"ID\":1,"
                + "\"AMOUNT\":1234.567,\"T\":\"1234.567\"},{\"ID\":2,\"AMOUNT\":-0.001,\"T\":\"-0.001\"},{\"ID\":3,\"AM"
                + "OUNT\":0.000,\"T\":\"0.000\"},{\"ID\":5,\"AMOUNT\":1.500,\"T\":\"1.500\"},{\"ID\":6,\"AMOUNT\":2.250"
                + ",\"T\":\"2.250\"}]");
        m.put("->filter(r|$r.ID->in([1, 3, 5, 6]))->select(~[ID, PRICE])->extend(~T: r|$r.PRICE->toOne()->toString("
                + "))->sort(~ID->ascending())",
                "ID Integer BIGINT Long, PRICE Float DOUBLE Double, T String VARCHAR String [{\"ID\":1,\"PRICE\":0.1,"
                + "\"T\":\"0.1\"},{\"ID\":3,\"PRICE\":0.0,\"T\":\"0.0\"},{\"ID\":5,\"PRICE\":0.0000001,\"T\":\"0.0\"},{"
                + "\"ID\":6,\"PRICE\":2.5,\"T\":\"2.5\"}]");
        m.put(LONG_FLOAT,
                "ID Integer BIGINT Long, PRICE Float DOUBLE Double, T String VARCHAR String [{\"ID\":2,\"PRICE\":-100"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000.0"
                + ",\"T\":\"-100000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
                + "00000000000.0\"}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, LIVE])->extend(~T: r|$r.LIVE->toOne()->toString())->sort(~ID->a"
                + "scending())",
                "ID Integer BIGINT Long, LIVE Boolean BOOLEAN Boolean, T String VARCHAR String [{\"ID\":1,\"LIVE\":tr"
                + "ue,\"T\":\"true\"},{\"ID\":2,\"LIVE\":false,\"T\":\"false\"},{\"ID\":3,\"LIVE\":false,\"T\":\"false\""
                + "},{\"ID\":5,\"LIVE\":true,\"T\":\"true\"},{\"ID\":6,\"LIVE\":true,\"T\":\"true\"}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, DAY])->extend(~T: r|$r.DAY->toOne()->toString())->sort(~ID->asc"
                + "ending())",
                "ID Integer BIGINT Long, DAY StrictDate DATE StrictDate, T String VARCHAR String [{\"ID\":1,\"DAY\":\""
                + "2024-02-29\",\"T\":\"2024-02-29\"},{\"ID\":2,\"DAY\":\"1890-01-01\",\"T\":\"1890-01-01\"},{\"ID\":3,"
                + "\"DAY\":\"1-01-01\",\"T\":\"0001-01-01\"},{\"ID\":5,\"DAY\":\"9999-12-31\",\"T\":\"9999-12-31\"},{\""
                + "ID\":6,\"DAY\":\"2024-01-31\",\"T\":\"2024-01-31\"}]");
        m.put("->filter(r|$r.ID != 4)->select(~[ID, AT])->extend(~T: r|$r.AT->toOne()->toString())->sort(~ID->ascen"
                + "ding())",
                "ID Integer BIGINT Long, AT DateTime TIMESTAMP MICROSECOND DateWithSubsecond, T String VARCHAR String"
                + " [{\"ID\":1,\"AT\":\"2024-02-29T12:34:56.123456000Z\",\"T\":\"2024-02-29T12:34:56.123456000Z\"},{\"I"
                + "D\":2,\"AT\":\"1969-12-31T23:59:59.999999000Z\",\"T\":\"1969-12-31T23:59:59.999999000Z\"},{\"ID\":3,"
                + "\"AT\":\"1-01-01T00:00:00.000001000Z\",\"T\":\"0001-01-01T00:00:00.000001000Z\"},{\"ID\":5,\"AT\":\""
                + "9999-12-31T23:59:59.999999000Z\",\"T\":\"9999-12-31T23:59:59.999999000Z\"},{\"ID\":6,\"AT\":\"2024-0"
                + "1-31T00:00:00.000000000Z\",\"T\":\"2024-01-31T00:00:00.000000000Z\"}]");
        m.put("->select(~[ID, AMOUNT, NAME])->extend(~[MORE: r|$r.AMOUNT > 1.0D, NONE: r|$r.NAME->isEmpty()])->sort"
                + "(~ID->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, NAME String VARCHAR String, MORE Bo"
                + "olean BOOLEAN Boolean, NONE Boolean BOOLEAN Boolean [{\"ID\":1,\"AMOUNT\":1234.567,\"NAME\":\"n1\",\""
                + "MORE\":true,\"NONE\":false},{\"ID\":2,\"AMOUNT\":-0.001,\"NAME\":\"é😀\",\"MORE\":false,\"NONE\":fals"
                + "e},{\"ID\":3,\"AMOUNT\":0.000,\"NAME\":\"\",\"MORE\":false,\"NONE\":false},{\"ID\":4,\"AMOUNT\":null"
                + ",\"NAME\":null,\"MORE\":false,\"NONE\":true},{\"ID\":5,\"AMOUNT\":1.500,\"NAME\":\"a\\\"b,c\",\"MORE"
                + "\":true,\"NONE\":false},{\"ID\":6,\"AMOUNT\":2.250,\"NAME\":\"n1\",\"MORE\":true,\"NONE\":false}]");
        m.put("->select(~[ID, AMOUNT])->extend(~V: r|if($r.ID > 2, |$r.ID, |0))->sort(~ID->ascending())",
                "ID Integer BIGINT Long, AMOUNT Decimal DECIMAL(18,3) BigDecimal, V Integer BIGINT Long [{\"ID\":1,\""
                + "AMOUNT\":1234.567,\"V\":0},{\"ID\":2,\"AMOUNT\":-0.001,\"V\":0},{\"ID\":3,\"AMOUNT\":0.000,\"V\":3},"
                + "{\"ID\":4,\"AMOUNT\":null,\"V\":4},{\"ID\":5,\"AMOUNT\":1.500,\"V\":5},{\"ID\":6,\"AMOUNT\":2.250,\""
                + "V\":6}]");
        m.put("->select(~[ID, G, AMOUNT])->extend(over(~G, ~ID->ascending()), ~[R: {p,w,r|$p->rowNumber($r)}])->sor"
                + "t(~ID->ascending())",
                "ID Integer BIGINT Long, G String VARCHAR String, AMOUNT Decimal DECIMAL(18,3) BigDecimal, R Integer "
                + "BIGINT Long [{\"ID\":1,\"G\":\"a\",\"AMOUNT\":1234.567,\"R\":1},{\"ID\":2,\"G\":\"a\",\"AMOUNT\":-0."
                + "001,\"R\":2},{\"ID\":3,\"G\":\"b\",\"AMOUNT\":0.000,\"R\":1},{\"ID\":4,\"G\":\"c\",\"AMOUNT\":null,\""
                + "R\":1},{\"ID\":5,\"G\":\"b\",\"AMOUNT\":1.500,\"R\":2},{\"ID\":6,\"G\":\"b\",\"AMOUNT\":2.250,\"R\":"
                + "3}]");
        m.put("->select(~[ID, G, AMOUNT])->extend(over(~G, ~ID->ascending()), ~[S: {p,w,r|$r.AMOUNT}: y|$y->sum()])"
                + "->sort(~ID->ascending())",
                "ID Integer BIGINT Long, G String VARCHAR String, AMOUNT Decimal DECIMAL(18,3) BigDecimal, S Decimal "
                + "DECIMAL(38,3) BigDecimal [{\"ID\":1,\"G\":\"a\",\"AMOUNT\":1234.567,\"S\":1234.567},{\"ID\":2,\"G\":"
                + "\"a\",\"AMOUNT\":-0.001,\"S\":1234.566},{\"ID\":3,\"G\":\"b\",\"AMOUNT\":0.000,\"S\":0.000},{\"ID\":"
                + "4,\"G\":\"c\",\"AMOUNT\":null,\"S\":null},{\"ID\":5,\"G\":\"b\",\"AMOUNT\":1.500,\"S\":1.500},{\"ID\""
                + ":6,\"G\":\"b\",\"AMOUNT\":2.250,\"S\":3.750}]");
        m.put(LITERALS,
                "ID Integer BIGINT Long, I Integer BIGINT Long, D Decimal DECIMAL(3,2) BigDecimal, F Float DOUBLE Dou"
                + "ble, T String VARCHAR String, B Boolean BOOLEAN Boolean, DAY StrictDate DATE StrictDate, AT DateTime"
                + " TIMESTAMP MICROSECOND DateWithSubsecond [{\"ID\":1,\"I\":1,\"D\":1.50,\"F\":0.5,\"T\":\"x\",\"B\":t"
                + "rue,\"DAY\":\"2024-01-02\",\"AT\":\"2024-01-02T03:04:05.123456000Z\"}]");
        m.put("->filter(r|$r.ID == 1)->select(~[ID])->extend(~[MONTH: r|%2024-01, KIND: r|same::Kind.B,"
                + " PAIR: r|pair($r.ID, 'a'), VARIANT: r|$r.ID->toVariant(), EITHER: r|if($r.ID == 1, |1, |'a')])",
                "ID Integer BIGINT Long, MONTH Date TEMPORAL_TEXT YearMonth, "
                + "KIND same::Kind VARCHAR String, PAIR Pair<Integer, String> STRUCT<first BIGINT, second VARCHAR> Link"
                + "edHashMap, VARIANT meta::pure::metamodel::variant::Variant JSON String, EITHER meta::pure::metamodel"
                + "::type::Any JSON Long [{\"ID\":1,\"MONTH\":\"2024-01\",\"KIND\":\"B\",\"PA"
                + "IR\":{\"first\":1,\"second\":\"a\"},\"VARIANT\":\"1\",\"EITHER\":1}]");
        m.put(TIME, "ID Integer BIGINT Long, T StrictTime TIME TimeWithSubsecond [{\"ID\":1,\"T\":\"10:30:00.123\"}]");
        m.put(DOCUMENT, "value meta::pure::metamodel::variant::Variant JSON String"
                + " [{\"value\":\"{\\\"b\\\":1,\\\"a\\\":[1,2.50,null,\\\"x\\\"]}\"}]");
        m.put(WHEN, "ID Integer BIGINT Long, V meta::pure::metamodel::variant::Variant JSON String"
                + " [{\"ID\":1,\"V\":\"\\\"2024-02-29T12:34:56.123456\\\"\"}]");
        m.put(MAP,
                "ID Integer BIGINT Long, M Map<String, Integer> MAP<VARCHAR,BIGINT> LinkedHashMap [{\"ID\":1,\"M\":{\""
                + "a\":1}}]");
        m.put(WHOLE_OR_FLOAT,
                "ID Integer BIGINT Long, N Number DOUBLE Double [{\"ID\":1,\"N\":1.0},{\"ID\":2,\"N\":2.5}]");
        m.put("|[1, 'a', true, %2024-01-02]",
                "value meta::pure::metamodel::type::Any TAGGED<Integer BIGINT, String VARCHAR, Boolean BOOLEAN, Stric"
                + "tDate DATE> Long|String|Boolean|StrictDate [{\"value\":1},{\"value\":\"a\"},{\"value\":true},{\"valu"
                + "e\":\"2024-01-02\"}]");
        m.put("|^same::Held(names=['x', 'y'], count=1, amount=1.50D, day=%2024-01-02, at=%2024-01-02T03:04:05)",
                "value same::Held STRUCT<names ARRAY<VARCHAR>, count BIGINT, amount DECIMAL(3,2), day DATE, at TIMEST"
                + "AMP, __id VARCHAR, __type VARCHAR> LinkedHashMap [{\"value\":{\"names\":[\"x\",\"y\"],\"count\":1,\""
                + "amount\":1.50,\"day\":\"2024-01-02\",\"at\":\"2024-01-02T03:04:05.000000000Z\"}}]");
        m.put("|list(['a', 'b'])",
                "value List<String> ARRAY<VARCHAR> ArrayList [{\"value\":[\"a\",\"b\"]}]");
        m.put("|%2024-01-02T03:04:05.123",
                "value DateTime TEMPORAL_TEXT DateWithSubsecond [{\"value\":\"2024-01-02T03:04:05.123000000Z\"}]");
        return m;
    }

    /** Every query asked of {@code session}, a database's as {@code on} says: what differs from the answers, by query. */
    static void ask(On on, Sessions.Session session) throws Exception {
        Map<String, String> differ = new TreeMap<>();
        for (Map.Entry<String, String> asked : ANSWERS.entrySet()) {
            String expected = on.otherwise().getOrDefault(asked.getKey(), asked.getValue());
            String answered;
            try {
                answered = answered(on, session, asked.getKey());
            } catch (com.legend.error.DataError | com.legend.error.NotImplementedException | IllegalStateException e) {
                answered = "failed: " + String.valueOf(e.getMessage()).lines().findFirst().orElse("");
            }
            // a failure by how it begins: which row met it first is the database's
            if (expected.startsWith("failed: ") ? !answered.startsWith(expected) : !answered.equals(expected)) {
                differ.put(asked.getKey(), "\n  is        " + answered + "\n  should be " + expected);
            }
        }
        assertTrue(ANSWERS.keySet().containsAll(on.otherwise().keySet()), "a query named otherwise is one asked");
        assertEquals(Map.of(), differ);
    }

    /** What reaches a writer: the columns and their units, then the rows; and the Arrow lite writes of them. */
    private static final class Read implements ResultSink {
        private List<ExecutionPlan.Column> columns = List.of();
        private List<Batch.Unit> units = List.of();
        private final List<List<Object>> rows = new ArrayList<>();
        private final StringWriter json = new StringWriter();
        private final ByteArrayOutputStream stream = new ByteArrayOutputStream();
        private final ResultSink rowsText = new JsonRowsWriter(json, ExecutionPlan.TdsResult.Shape.RELATION);
        private final ResultSink arrow = new ArrowWriter(stream, Map.of());
        private String refused = "";

        @Override
        public void columns(List<ExecutionPlan.Column> told, List<Batch.Unit> held) throws IOException {
            columns = told;
            units = held;
            rowsText.columns(told, held);
            arrow.columns(told, held);
        }

        @Override
        public void batch(Batch batch) throws IOException {
            for (int r = 0; r < batch.size(); r++) {
                rows.add(new ArrayList<>(batch.row(r)));
            }
            rowsText.batch(batch);
            if (refused.isEmpty()) {
                try {
                    arrow.batch(batch);
                } catch (IllegalStateException e) {
                    refused = " [no Arrow: " + e.getMessage() + "]";
                }
            }
        }

        @Override
        public void end() throws IOException {
            rowsText.end();
            if (refused.isEmpty()) {
                arrow.end();
            }
        }

        String told() {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < columns.size(); i++) {
                ExecutionPlan.Column c = columns.get(i);
                s.append(i == 0 ? "" : ", ").append(c.name()).append(' ').append(c.type()).append(' ').append(c.slot());
                if (String.valueOf(c.slot()).equals("TIMESTAMP")) {
                    s.append(' ').append(units.get(i));
                }
                List<String> kinds = rows.stream().map(row -> kind(row.get(columns.indexOf(c)))).filter(k -> !k.isEmpty())
                        .distinct().toList();
                s.append(' ').append(String.join("|", kinds));
            }
            return s + " " + json + refused;
        }

        private static String kind(@com.legend.base.Nullable Object cell) {
            return cell == null ? "" : cell.getClass().getSimpleName();
        }
    }

    /** What {@code query} answers on {@code session}: its columns, its rows as JSON, and why Arrow refused them, if it did. */
    static String answered(On on, Sessions.Session session, String query) throws Exception {
        var model = com.legend.Compiler.compileModel("Enum same::Kind { A, B }\nClass same::Held { names: String[*];"
                + " count: Integer[1]; amount: Decimal[1]; day: StrictDate[1]; at: DateTime[1]; }\n###Relational\n"
                + "Database same::DB ( Table T ( " + String.join(", ", COLUMNS) + " ) )\n###Connection\nRelationalDatabaseConnection same::Conn { store: same::DB; " + on.connection() + " }\n"
                + "###Runtime\nRuntime same::RT { mappings: []; connections: [ same::DB: [ c1: same::Conn ] ]; }\n");
        boolean ofTheTable = !query.startsWith("|");
        var plan = com.legend.Compiler.query(model, (ofTheTable ? "#>{same::DB.T}#" : "") + query).plan("same::RT");
        ExecutionPlan.Sql sql = plan.statement();
        PlannedSql sent = PlannedSql.fromPlan(ofTheTable ? withRows(on, sql.statement()) : sql.statement());
        Read read = new Read();
        try (var run = com.legend.base.RunScope.enter()) {
            Statements st = session.statements();
            st.check(sql.target());
            boolean[] begun = {false};
            st.batches(sent, sql.slots(), List.of(), plan.columns(), 4096, batch -> {
                if (!begun[0]) {
                    read.columns(batch.columns(), batch.units());
                    begun[0] = true;
                }
                if (batch.size() > 0) {
                    read.batch(batch);
                }
            });
            read.end();
        }
        return read.told();
    }

    /** {@code sql} with the table's rows its own: nothing is made in the database. */
    private static String withRows(On on, String sql) {
        java.util.regex.Matcher from = java.util.regex.Pattern.compile("FROM ([\"`]?)([Tt])\\1 AS").matcher(sql);
        assertTrue(from.find(), sql);
        return from.replaceAll(java.util.regex.Matcher.quoteReplacement(
                "FROM (" + rows(on, from.group(1), from.group(2).equals("t")) + ") AS"));
    }

    /** The rows as one SELECT a row, each cell cast to the type {@code on} holds its column in, the columns' names quoted
     *  and cased as the statement writes the table's. */
    private static String rows(On on, String quote, boolean lower) {
        List<String> selects = new ArrayList<>();
        for (String[] row : ROWS) {
            List<String> cells = new ArrayList<>();
            for (int i = 0; i < row.length; i++) {
                String[] column = COLUMNS.get(i).split(" ", 3);
                String type = on.types().getOrDefault(column[1], column[1]);
                cells.add("CAST(" + (row[i] == null ? "NULL" : "'" + row[i] + "'") + " AS " + type + ") AS " + quote
                        + (lower ? column[0].toLowerCase(java.util.Locale.ROOT) : column[0]) + quote);
            }
            selects.add("SELECT " + String.join(", ", cells));
        }
        return String.join(" UNION ALL ", selects);
    }
}
