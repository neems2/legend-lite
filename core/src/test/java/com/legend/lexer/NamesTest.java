package com.legend.lexer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/** A source's tokens answer one {@code String} for each name it writes, in every slice and range of them. */
class NamesTest {

    @Test
    void aNameWrittenTwiceIsOneString() {
        TokenStream tokens = Lexer.tokenize("Class my::Person { name: my::Name[1]; } Class my::Name { }");
        assertEquals("my", tokens.text(1));
        assertSame(tokens.text(1), tokens.text(7));
        assertEquals("my::Name", tokens.name(tokens.start(7), tokens.end(9)));
        assertSame(tokens.name(tokens.start(7), tokens.end(9)), tokens.name(tokens.start(16), tokens.end(18)));
    }

    @Test
    void aSliceAndARangeShareTheirSourcesNames() {
        String source = "f(this) + g(this)";
        TokenStream tokens = Lexer.tokenize(source);
        String written = tokens.text(2);
        assertEquals("this", written);
        assertSame(written, tokens.slice(5, tokens.count()).text(2));
        assertSame(written, tokens.lexRange(source.indexOf("g("), source.length()).text(2));
    }

    @Test
    void aLongTextIsNotKept() {
        String text = "'" + "x".repeat(200) + "'";
        TokenStream tokens = Lexer.tokenize(text + " " + text);
        assertEquals(text, tokens.text(0));
        assertNotSame(tokens.text(0), tokens.text(1));
    }

    @Test
    void everyNameOfALargeSourceIsFoundAgain() {
        StringBuilder source = new StringBuilder();
        for (int i = 0; i < 5_000; i++) {
            source.append("name").append(i).append(' ');
        }
        String once = source.toString();
        TokenStream tokens = Lexer.tokenize(once + once);
        assertEquals(10_000, tokens.count());
        for (int i = 0; i < 5_000; i++) {
            assertEquals("name" + i, tokens.text(i));
            assertSame(tokens.text(i), tokens.text(i + 5_000));
        }
    }
}
