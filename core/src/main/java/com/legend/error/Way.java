// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.error;

/** What a command is given to go on where a refusal stopped it, as the refusal's sentence names it: every road spells it as
 *  whoever asks there writes it, Python and a page each in their own reader of a raise. */
public enum Way {
    /** A dataset whose file, or a view whose rows, may be none. */
    MAY_BE_EMPTY,
    /** Columns that a file may lack. */
    MAY_BE_MISSING,
    /** The delivery's own id. */
    REQUEST,
    /** A refresh whose barrier does not hold, landed all the same. */
    IGNORE_BARRIER;

    /** As the command's document has it, the server's and every road's of no other spelling: {@code of}, the dataset. */
    public String member(String of) {
        return switch (this) {
            case MAY_BE_EMPTY -> "\"mayBeEmpty\": [\"" + of + "\"]";
            case MAY_BE_MISSING -> "\"mayBeMissing\": [\"" + of.replace(", ", "\", \"") + "\"]";
            case REQUEST -> "\"request\"";
            case IGNORE_BARRIER -> "\"barrier\": \"ignore\"";
        };
    }

    /** As the command line has it. */
    public String option(String of) {
        return switch (this) {
            case MAY_BE_EMPTY -> "--may-be-empty " + quoted(of);
            case MAY_BE_MISSING -> java.util.Arrays.stream(of.split(", ")).map(c -> "--may-be-missing " + quoted(c)).collect(
                    java.util.stream.Collectors.joining(" "));
            case REQUEST -> "--request";
            case IGNORE_BARRIER -> "--ignore-barrier";
        };
    }

    private static String quoted(String name) {
        return name.contains(" ") ? "'" + name + "'" : name;
    }
}
