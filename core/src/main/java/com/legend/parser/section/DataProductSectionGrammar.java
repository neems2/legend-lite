// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.parser.section;

import com.legend.lexer.Lexer;
import com.legend.lexer.TokenStream;
import com.legend.lexer.TokenType;
import com.legend.parser.TokenStreamCursor;
import com.legend.protocol.Protocol;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * THE {@code ###DataProduct} grammar, the part lite carries (docs/DEPLOYMENT_DESIGN_2026_11_14.md §7, step 2; register
 * data-product-shape). Legend's own grammar is closed -- legend-engine's public history never held it -- so the forms legend-studio
 * shows written (its round-trip fixtures' comments, {@code TEST_DATA__DataProductRoundtrip.ts}) are kept exactly:
 *
 * <pre>
 * DataProduct &lt;&lt;p::P.s&gt;&gt; {p::P.t = 'v'} x::A
 * {
 *   title: 'Test title'
 *   description: 'Test description'
 *   accessPoints: [
 *     group &lt;&lt;p::P.s&gt;&gt; ('Group description') [
 *       myId ('Id description'): LH(Snowflake, |1)classification1,
 *       latest: LH(Snowflake, |1)classification1
 *     ]
 *   ]
 * }
 * </pre>
 *
 * Access points written outside a group are the default group the engine makes of them ({@code default}, "The default
 * access group", as the fixtures hold). Lite's own spellings: a model access group, {@code id ('...') Model { mapping:
 * m::M; } [ ... ]} (Studio shows none written), and an access point with no target, {@code LH(|...)} (upstream's target
 * is optional). Every other field of upstream's data product is refused by name until lite carries it.
 *
 * <p>The engine's dialect never reaches here: it refuses the section as unknown, in its own words.
 */
public final class DataProductSectionGrammar implements ElementwiseSectionGrammar {

    /** The one stateless instance the registry hands out. */
    public static final DataProductSectionGrammar INSTANCE = new DataProductSectionGrammar();

    /** The group the engine makes of the access points written outside one (legend-studio's fixtures). */
    public static final String DEFAULT_GROUP = "default";
    public static final String DEFAULT_GROUP_DESCRIPTION = "The default access group";

    /** Upstream's other fields, refused by name: lite does not carry them yet. */
    private static final Set<String> NOT_CARRIED = Set.of("icon", "deliveryFrequency", "coverageRegions",
            "supportInfo", "type", "owner", "nativeModelAccess", "sampleValues", "operationalMetadata", "testSuites",
            "prodDataProductOverride", "expertise");

    private DataProductSectionGrammar() {
    }

    @Override
    public String name() {
        return "DataProduct";
    }

    @Override
    public String qualifiedNameOf(Protocol.Element e) {
        return Protocol.pathOf(e);
    }

    @Override
    public Protocol.Element parseOne(TokenStreamCursor c) {
        if (c.dialect().refusesLiteExtensions()) {
            throw c.error("'DataProduct' is not a known section parser");
        }
        SectionParse.Head h = SectionParse.head(c, "DataProduct");
        c.expect(TokenType.BRACE_OPEN);
        String title = null;
        String description = null;
        List<Protocol.PAccessPointGroup> groups = null;
        Set<String> seen = new HashSet<>();
        while (!c.atEnd() && c.peek() != TokenType.BRACE_CLOSE) {
            String key = c.parseIdentifier();
            if (!seen.add(key)) {
                throw c.error("the data product's '" + key + "' is written twice");
            }
            if (NOT_CARRIED.contains(key)) {
                throw c.error("the data product's '" + key + "' is not carried by lite yet");
            }
            c.expect(TokenType.COLON);
            switch (key) {
                case "title" -> title = SectionParse.stringValue(c);
                case "description" -> description = SectionParse.stringValue(c);
                case "accessPoints" -> groups = accessPoints(c);
                default -> throw c.error("unknown data product field: " + key + " (title, description, accessPoints)");
            }
        }
        c.expect(TokenType.BRACE_CLOSE);
        if (groups == null) {
            throw c.error("the data product " + h.name() + " writes no accessPoints");
        }
        return new Protocol.PDataProduct(h.pkg(), h.name(), h.dec().stereotypes(), h.dec().taggedValues(), title,
                description, groups, c.spanOf(h.declStart(), c.pos() - 1));
    }

    /** {@code text}, which starts with a data product, with the model access group {@code id} over {@code mapping} written before
     *  that product's groups, and nothing that is there changed: access points outside a group are put in the group they are
     *  read as. */
    public static String withModelGroup(String text, String id, String description, String mapping) {
        TokenStream tokens = Lexer.tokenize(text);
        int open = 0;
        for (int depth = 0; !(depth == 1 && tokens.text(open).equals("accessPoints")
                && tokens.type(open + 1) == TokenType.COLON); open++) {
            depth += nesting(tokens.type(open));
        }
        open += 2;
        int first = open + 1;
        // the first access point outside a group has its colon where a group has its bracket
        boolean loose = false;
        for (int at = first, depth = 0; depth >= 0 && !(depth == 0 && tokens.type(at) == TokenType.BRACKET_OPEN); at++) {
            loose |= depth == 0 && tokens.type(at) == TokenType.COLON;
            depth += nesting(tokens.type(at));
        }
        int close = first;
        for (int depth = 0; !(depth == 0 && tokens.type(close) == TokenType.BRACKET_CLOSE); close++) {
            depth += nesting(tokens.type(close));
        }
        boolean none = close == first;
        int start = tokens.lineStart(tokens.startLine(first));
        String line = tokens.startLine(first) == tokens.startLine(open) ? " " : (text.startsWith("\r\n", start - 2) ? "\r\n" : "\n")
                + text.substring(start, tokens.start(first));
        String group = line + id + " ('" + description + "') Model { mapping: " + mapping + "; } [ ]" + (none ? "" : ",")
                + (loose ? line + DEFAULT_GROUP + " ('" + DEFAULT_GROUP_DESCRIPTION + "') [" : "");
        return text.substring(0, tokens.end(open)) + group + text.substring(tokens.end(open), tokens.start(close))
                + (loose ? "] " : "") + text.substring(tokens.start(close));
    }

    private static final Set<TokenType> OPEN = Set.of(TokenType.PAREN_OPEN, TokenType.BRACE_OPEN, TokenType.BRACKET_OPEN);
    private static final Set<TokenType> CLOSE =
            Set.of(TokenType.PAREN_CLOSE, TokenType.BRACE_CLOSE, TokenType.BRACKET_CLOSE);

    private static int nesting(TokenType type) {
        return OPEN.contains(type) ? 1 : CLOSE.contains(type) ? -1 : 0;
    }

    /** {@code [ item, ... ]}: access points outside a group (the default group) or groups, never both. */
    private static List<Protocol.PAccessPointGroup> accessPoints(TokenStreamCursor c) {
        c.expect(TokenType.BRACKET_OPEN);
        List<Protocol.PAccessPointGroup> groups = new ArrayList<>();
        List<Protocol.PLakehouseAccessPoint> loose = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        while (!c.atEnd() && c.peek() != TokenType.BRACKET_CLOSE) {
            String id = c.parseIdentifier();
            TokenStreamCursor.Decorations dec = c.parseDecorations();
            String description = described(c);
            if (c.peek() == TokenType.COLON) {
                loose.add(accessPoint(c, id, dec, description));
            } else {
                if (!dec.taggedValues().isEmpty()) {
                    throw c.error("the access point group " + id + "'s tagged values are not carried by lite yet");
                }
                if (!ids.add(id)) {
                    throw c.error("the access point group " + id + " is written twice");
                }
                groups.add(group(c, id, description, dec.stereotypes()));
            }
            if (c.peek() != TokenType.BRACKET_CLOSE) {
                c.expect(TokenType.COMMA);
            }
        }
        c.expect(TokenType.BRACKET_CLOSE);
        if (!loose.isEmpty() && !groups.isEmpty()) {
            throw c.error("access points written outside a group beside groups: write each in a group");
        }
        if (!loose.isEmpty()) {
            groups.add(new Protocol.PAccessPointGroup(DEFAULT_GROUP, DEFAULT_GROUP_DESCRIPTION, List.of(), null, loose));
        }
        return groups;
    }

    /** {@code ('...')}, or nothing. */
    private static @com.legend.base.Nullable String described(TokenStreamCursor c) {
        if (c.peek() != TokenType.PAREN_OPEN) {
            return null;
        }
        c.advance();
        String d = SectionParse.stringValue(c);
        c.expect(TokenType.PAREN_CLOSE);
        return d;
    }

    /** {@code [ ap, ... ]} for a default group, {@code Model { mapping: m::M; } [ ap, ... ]} for a model group. */
    private static Protocol.PAccessPointGroup group(TokenStreamCursor c, String id,
            @com.legend.base.Nullable String description, List<Protocol.PStereotype> stereotypes) {
        String mapping = null;
        if (c.peek() != TokenType.BRACKET_OPEN) {
            String kind = c.parseIdentifier();
            if (!kind.equals("Model")) {
                throw c.error("the access point group " + id + " is '" + kind + "': a group is [ ... ] or"
                        + " Model { mapping: ...; } [ ... ]");
            }
            c.expect(TokenType.BRACE_OPEN);
            while (!c.atEnd() && c.peek() != TokenType.BRACE_CLOSE) {
                String key = c.parseIdentifier();
                if (!key.equals("mapping") || mapping != null) {
                    throw c.error("the model access group " + id + "'s '" + key + "' is not carried by lite yet"
                            + " (mapping, once)");
                }
                c.expect(TokenType.COLON);
                mapping = Protocol.unquotePath(c.parseQualifiedName());
                c.expect(TokenType.SEMI_COLON);
            }
            c.expect(TokenType.BRACE_CLOSE);
            if (mapping == null) {
                throw c.error("the model access group " + id + " names no mapping");
            }
        }
        c.expect(TokenType.BRACKET_OPEN);
        List<Protocol.PLakehouseAccessPoint> points = new ArrayList<>();
        while (!c.atEnd() && c.peek() != TokenType.BRACKET_CLOSE) {
            String apId = c.parseIdentifier();
            TokenStreamCursor.Decorations dec = c.parseDecorations();
            points.add(accessPoint(c, apId, dec, described(c)));
            if (c.peek() != TokenType.BRACKET_CLOSE) {
                c.expect(TokenType.COMMA);
            }
        }
        c.expect(TokenType.BRACKET_CLOSE);
        return new Protocol.PAccessPointGroup(id, description, stereotypes, mapping, points);
    }

    /** {@code : LH(Target, |lambda)classification}, the target and the classification each optional. */
    private static Protocol.PLakehouseAccessPoint accessPoint(TokenStreamCursor c, String id,
            TokenStreamCursor.Decorations dec, @com.legend.base.Nullable String description) {
        if (!dec.taggedValues().isEmpty()) {
            throw c.error("the access point " + id + " writes tagged values, which upstream's access points do not have:"
                    + " a stereotype, <<a::Profile.name>>, is what one carries");
        }
        c.expect(TokenType.COLON);
        String kind = c.parseIdentifier();
        if (!kind.equals("LH")) {
            throw c.error("the access point " + id + " is '" + kind + "': lite carries lakehouse access points,"
                    + " LH(...)");
        }
        c.expect(TokenType.PAREN_OPEN);
        String target = null;
        // a target is a name before a comma; else the function starts here, any parameters first
        if (c.isIdentifierToken(c.peek()) && c.peek(1) == TokenType.COMMA) {
            target = c.parseIdentifier();
            c.expect(TokenType.COMMA);
        }
        int from = c.pos();
        int depth = 0;
        while (!(c.peek() == TokenType.PAREN_CLOSE && depth == 0)) {
            if (c.atEnd()) {
                throw c.error("the access point " + id + "'s function is not closed");
            }
            depth += nesting(c.peek());
            c.advance();
        }
        var spec = com.legend.parser.SpecParser.parse(c.tokens().slice(from, c.pos()), c.dialect());
        if (!(spec instanceof com.legend.protocol.spec.LambdaFunction lambda)) {
            throw c.error("the access point " + id + "'s function is a lambda, |<expression>");
        }
        c.expect(TokenType.PAREN_CLOSE);
        String classification = c.isIdentifierToken(c.peek()) ? c.parseIdentifier() : null;
        return new Protocol.PLakehouseAccessPoint(id, dec.stereotypes(), description, target, classification, lambda,
                false);
    }
}
