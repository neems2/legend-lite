package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;

/** Scratch: one generated function's body as Pure text; never committed. */
public final class ShowGen {
    public static void main(String[] args) throws Exception {
        String text = Files.readString(Path.of(args[0]));
        var ctx = com.legend.Compiler.compileModel(text);
        ctx.functionFqns();
        for (int i = 1; i < args.length; i++) {
            for (var tf : ctx.findFunction(args[i])) {
                System.out.println("== " + args[i] + " params " + tf.parameters().size());
                tf.body().ifPresent(body -> body.forEach(v -> System.out.println(
                        com.legend.protocol.PureComposer.valueSpecification(v, com.legend.protocol.PureComposer.Style.PRETTY))));
            }
        }
    }
}
