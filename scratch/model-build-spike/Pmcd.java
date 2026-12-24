package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;

/** Scratch: a model's text to its protocol JSON, no source information. */
public final class Pmcd {
    public static void main(String[] args) throws Exception {
        String text = Files.readString(Path.of(args[0]));
        String json = com.legend.parser.PmcdParser.parseDocument(text, false);
        Files.writeString(Path.of(args[1]), json);
        System.out.println(json.length() + " chars");
    }
}
