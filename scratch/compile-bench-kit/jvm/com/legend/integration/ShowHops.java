package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;

/** Scratch: the first class set of a model with at least N join hops, as Pure text; never committed. */
public final class ShowHops {
    public static void main(String[] args) throws Exception {
        var ctx = com.legend.Compiler.compileModel(Files.readString(Path.of(args[0])));
        int want = Integer.parseInt(args[1]);
        int max = Integer.parseInt(args[2]);
        for (String fqn : ctx.functionFqns()) {
            if (!fqn.contains("$class$")) continue;
            for (var tf : ctx.findFunction(fqn)) {
                if (tf.body().isEmpty()) continue;
                StringBuilder sb = new StringBuilder();
                tf.body().get().forEach(v -> sb.append(com.legend.protocol.PureComposer.valueSpecification(v, com.legend.protocol.PureComposer.Style.PRETTY)));
                String text = sb.toString();
                int hops = text.split("legacyNavigate", -1).length - 1;
                if (hops == want && text.length() < max) {
                    System.out.println("== " + fqn + " (" + hops + " hops, " + text.length() + " chars)");
                    System.out.println(text);
                    return;
                }
            }
        }
    }
}
