package com.legend.compiler.spec;
import com.legend.compiler.element.*;
import com.legend.model.*;
import java.nio.file.*;
/** OneTree <model> <out folder> <function>...: each generated function's typed body as its fingerprint is taken of */
public final class OneTree {
    public static void main(String[] a) throws Exception {
        ModelContext model = com.legend.Compiler.buildModule(com.legend.Compiler.parseModel(Files.readString(Path.of(a[0])))).context();
        for (int i = 2; i < a.length; i++) {
            for (var fn : model.findFunction(a[i])) {
                if (fn.definition() instanceof FunctionDefinition d && d.synthesizedFrom() != null) {
                    var body = Fingerprint.class.getDeclaredMethod("body", SpecCompiler.class, TypedFunction.class);
                    body.setAccessible(true);
                    Files.writeString(Path.of(a[1], a[i].replaceAll("[^A-Za-z0-9]+", "_") + ".txt"),
                            body.invoke(null, new SpecCompiler(model), fn).toString().replace("(", "(\n").replace("), ", "),\n"));
                }
            }
        }
    }
}
