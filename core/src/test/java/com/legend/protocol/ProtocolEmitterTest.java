package com.legend.protocol;

import com.legend.protocol.Protocol.PClass;
import com.legend.protocol.Protocol.PProperty;
import com.legend.protocol.Protocol.PSection;
import com.legend.protocol.Protocol.PSectionIndex;
import com.legend.protocol.Protocol.PureModelContextData;
import com.legend.protocol.SourceInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Structural facts of {@link ProtocolEmitter} that need no referee: an absent
 * upper bound is omitted, strings escape the way Jackson escapes. The
 * byte-identity pins that lived here (17 hand-copied JSON strings, captured
 * 2026-08-04 from engine 4.133.0 and re-derived by nothing) are the seeds of
 * the LIVE differential now — {@code ProtocolSeedParityTest} in
 * parser-equivalence compares the same sources against the referee on every
 * run (upstream boundary batch 6, 2026-09-11); core holds no wire golden.
 */
class ProtocolEmitterTest {

    /** {@code NON_NULL}: a {@code [1..*]} upper bound is null upstream and vanishes from the wire. */
    @Test
    void nullUpperBoundIsOmittedNotEmittedAsNull() {
        PClass c = new PClass("m", "C", List.of(), List.of(),
                List.of(new PProperty("xs",
                        new com.legend.protocol.TypeExpression.NameRef("String", new SourceInfo("", 1, 1, 1, 1)),
                        new com.legend.protocol.Multiplicity.Concrete(1, null),
                        List.of(), List.of(),
                        new SourceInfo("", 1, 1, 1, 1), null)),
                List.of(), List.of(), List.of(), List.of(), false, new SourceInfo("", 1, 1, 1, 1));
        String json = ProtocolEmitter.emit(new PureModelContextData(List.of(c)));

        org.junit.jupiter.api.Assertions.assertTrue(json.contains("\"multiplicity\":{\"lowerBound\":1}"),
                "an absent upper bound must be omitted entirely, not rendered as null: " + json);
        org.junit.jupiter.api.Assertions.assertFalse(json.contains("upperBound"), json);
    }

    /** Strings are escaped the way Jackson escapes them, or the bytes diverge on any quoted name. */
    @Test
    void stringEscapingMatchesJackson() {
        PClass c = new PClass("m", "A\"B\\C\nD", List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), false, new SourceInfo("", 1, 1, 1, 1));
        assertEquals("\"A\\\"B\\\\C\\nD\"",
                ProtocolEmitter.emit(new PureModelContextData(List.of(c)))
                        .replaceAll(".*\"name\":(\".*?[^\\\\]\"),\"original.*", "$1"));
    }

    /** The room a model's text starts with is how much is set aside, never what is written: with a span and
     *  without one, since a model missing a span is written a second time; and with its spans left out. */
    @Test
    void aModelIsWrittenTheSameWhateverRoomItStartsWith() {
        for (SourceInfo span : new SourceInfo[] {new SourceInfo("", 1, 1, 1, 1), null}) {
            PClass c = new PClass("m", "C", List.of(), List.of(), List.of(),
                    List.of(), List.of(), List.of(), List.of(), false, span);
            PureModelContextData model = new PureModelContextData(List.of(c));
            String written = ProtocolEmitter.emit(model);
            assertEquals(span != null, written.contains("sourceInformation"), written);
            String spanless = SourceInformation.stripAll(written);
            String elements = ProtocolEmitter.emitElements(List.of(c), null, 1024, true);
            assertTrue(written.contains(elements), elements);
            for (int room : new int[] {0, 1, written.length() - 1, written.length(), 1 << 20}) {
                assertEquals(written, ProtocolEmitter.emit(model, room, true), "started with room for " + room);
                assertEquals(spanless, ProtocolEmitter.emit(model, room, false),
                        "without its spans, started with room for " + room);
                assertEquals(elements, ProtocolEmitter.emitElements(List.of(c), null, room, true),
                        "the elements, started with room for " + room);
                assertEquals(SourceInformation.stripAll(elements),
                        ProtocolEmitter.emitElements(List.of(c), null, room, false),
                        "the elements without their spans, started with room for " + room);
                assertEquals("[]", ProtocolEmitter.emitElements(List.of(c), java.util.Set.of("mapping"), room, false),
                        "no element of the kind asked for, started with room for " + room);
            }
        }
    }

    /** A wire's spans are taken out as a reader would that dropped each one and wrote the rest again: a span first,
     *  last, alone or beside another; one whose text holds quotes, commas and brackets; and a key or a text that only
     *  looks like a span's. */
    @Test
    void aWireWithoutItsSpansIsTheOneReadStrippedAndWrittenAgain() {
        for (String wire : new String[] {
                "{\"a\":1,\"sourceInformation\":{\"endColumn\":1,\"sourceId\":\"a\\\"},]b\\\\\",\"startLine\":2},"
                        + "\"b\":\"sourceInformation\"}",
                "{\"sourceInformation\":{\"endColumn\":1},\"b\":[1,2]}",
                "{\"b\":[1,2],\"sourceInformation\":{\"endColumn\":1}}",
                "{\"sourceInformation\":{\"endColumn\":1}}",
                "[{\"classSourceInformation\":{\"a\":[{}]},\"sourceInformation\":{},"
                        + "\"b\":[{\"sourceInformation\":{}},{\"c\":null,\"SourceInformation\":7,\"d\":-1.5e3}]}]",
                "{\"xsourceInformation\":1,\"sourceInformationX\":{\"sourceInformation\":2,\"k\":true},"
                        + "\"ourceInformation\":\"\\\"sourceInformation\\\":\"}",
                "[]",
        }) {
            assertEquals(SourceInformation.stripAll(wire),
                    ProtocolEmitter.withoutSpans(new StringBuilder(wire)).toString(), wire);
        }
    }

    /** A value that is no JSON is refused as a reader would refuse it, since no reader sees this text before it is
     *  answered: every scalar the reader takes is kept, and each it refuses is refused, wherever it stands. */
    @Test
    void aWireWithoutItsSpansHoldsEachScalarToJson() {
        for (String scalar : new String[] {"0", "-0", "-0.0", "7", "12", "1.5", "1.50", "1e3", "1E3", "1e+3", "1.0E-10",
                "123456789012345678901234567890", "true", "false", "null",
                "Infinity", "-Infinity", "NaN", "007", "01", "-01", ".5", "1.", "+1", "1e", "1e+", "--1", "tru", "nulls",
                "0x10", "1.5D", "-"}) {
            for (String wire : new String[] {
                    "{\"a\":" + scalar + ",\"sourceInformation\":{\"endColumn\":1}}",
                    "{\"sourceInformation\":{\"endColumn\":1},\"a\":[1," + scalar + "]}",
                    "[" + scalar + "]"}) {
                String read;
                try {
                    read = SourceInformation.stripAll(wire);
                } catch (IllegalArgumentException refused) {
                    org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                            () -> ProtocolEmitter.withoutSpans(new StringBuilder(wire)), wire);
                    continue;
                }
                assertEquals(com.legend.json.Json.parse(read),
                        com.legend.json.Json.parse(ProtocolEmitter.withoutSpans(new StringBuilder(wire)).toString()), wire);
            }
        }
    }

    /** A model that holds such a value is refused where its spans are left out, the whole model and its elements
     *  alike, never answered as text that is no JSON. */
    @Test
    void aModelWithAValueThatIsNoJsonIsRefusedWithoutItsSpans() {
        SourceInfo at = new SourceInfo("", 1, 1, 1, 1);
        for (double value : new double[] {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN}) {
            Protocol.PFunction f = new Protocol.PFunction("m", "f", List.of(), List.of(), List.of(),
                    new TypeExpression.NameRef("Float", at), new Multiplicity.Concrete(1, 1),
                    List.of(new com.legend.protocol.spec.CFloat(value, null, at)),
                    List.of(), List.of(), List.of(), List.of(), List.of(), at);
            for (org.junit.jupiter.api.function.Executable write : List.<org.junit.jupiter.api.function.Executable>of(
                    () -> ProtocolEmitter.emit(new PureModelContextData(List.of(f)), 1024, false),
                    () -> ProtocolEmitter.emitElements(List.of(f), null, 1024, false))) {
                IllegalStateException refused =
                        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, write);
                assertTrue(refused.getMessage().contains(value + " where a JSON value belongs"), refused.getMessage());
            }
        }
    }
}
