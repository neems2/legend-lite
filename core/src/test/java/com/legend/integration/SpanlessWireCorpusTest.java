package com.legend.integration;

import com.legend.door.Parse;
import com.legend.json.Json;
import com.legend.protocol.SourceInformation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Over the stress corpus, a model written without its spans is the JSON of the one written with them, read back and
 * stripped: the writer takes them out of its own text, and this holds that text to what a JSON reader makes of it.
 */
class SpanlessWireCorpusTest {

    private static final Json.Config DEEP = new Json.Config(4096);

    /** A larger file's JSON does not fit the heap as two trees; the largest is the same services many times over. */
    private static final int LARGEST_READ_AS_TREES = 1_000_000;

    @Test
    void eachFileWithoutSpansIsItsStrippedJson() throws Exception {
        int read = 0;
        for (StressCorpus.File f : StressCorpus.everyStressFile()) {
            if (f.text().length() > LARGEST_READ_AS_TREES) {
                continue;
            }
            read++;
            Json.Obj stripped = (Json.Obj) Json.parse(SourceInformation.stripAll(Parse.documentJson(f.text(), true)), DEEP);
            String spanless = Parse.documentJson(f.text(), false);
            assertFalse(spanless.contains("ourceInformation\":"), "a span is left in " + f.name());
            assertEquals(stripped, Json.parse(spanless, DEEP), f.name());
            assertEquals(stripped.get("elements"), Json.parse(Parse.elementsJson(f.text(), null), DEEP),
                    "the elements of " + f.name());
        }
        assertTrue(read > 200, "the corpus was read: " + read + " files");
    }
}
