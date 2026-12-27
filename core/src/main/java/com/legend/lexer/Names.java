package com.legend.lexer;

/**
 * The names of one source: one {@code String} for each distinct run of characters short enough to be a name. A model
 * writes each of its names many times, and everything after the parser looks names up by their text: two that are one
 * object compare without reading a character, and hash once. It lives as long as the source's tokens, whose slices
 * all share it.
 */
final class Names {

    /** The longest run of characters shared: a name's, never a long text's. */
    private static final int LONGEST = 120;

    /** The strings, open-addressed by their hash, at most half full. */
    private String[] held = new String[1 << 8];
    private int count;

    /** The characters of {@code source} from {@code start} to {@code end}. */
    synchronized String of(String source, int start, int end) {
        int length = end - start;
        if (length == 0 || length > LONGEST) {
            return source.substring(start, end);
        }
        int hash = 0;
        for (int i = start; i < end; i++) {
            hash = 31 * hash + source.charAt(i);
        }
        int at = place(hash, held);
        for (String name = held[at]; name != null; name = held[at]) {
            if (name.length() == length && source.startsWith(name, start)) {
                return name;
            }
            at = next(at, held);
        }
        String name = source.substring(start, end);
        held[at] = name;
        if (++count * 2 > held.length) {
            grow();
        }
        return name;
    }

    private void grow() {
        String[] wider = new String[held.length * 2];
        for (String name : held) {
            if (name != null) {
                int at = place(name.hashCode(), wider);
                while (wider[at] != null) {
                    at = next(at, wider);
                }
                wider[at] = name;
            }
        }
        held = wider;
    }

    /** Where a string of {@code hash} (its {@code hashCode}) is looked for first in {@code table}. */
    private static int place(int hash, String[] table) {
        return (hash ^ (hash >>> 16)) & (table.length - 1);
    }

    private static int next(int at, String[] table) {
        return (at + 1) & (table.length - 1);
    }
}
