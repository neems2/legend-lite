// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.error.DataError;
import com.legend.error.LegendCompileException;
import com.legend.error.NotImplementedException;
import com.legend.planner.PublicFile;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/** The server program's {@code publish}: the one file that gives a project's data spaces to other teams ({@link PublicFile}),
 *  printed. It opens no database. */
final class PublishCommand {

    static final int PUBLISHED = 0;
    static final int REFUSED = 1;
    static final int NOT_UNDERSTOOD = 2;

    static final String USAGE = """
            legend-lite publish --model PATH... [--dependency PATH]... [--data-space NAME]... [--help]
              --model PATH         the project: a .pure file, or a folder with every .pure file under it; repeatable
            """ + ModelFiles.DEPENDENCY_USAGE + """
              --data-space NAME    a data space to give; repeatable. None is needed where the project has one alone
            Prints one Pure file, for other teams to use: each data space, the classes it reaches, the mappings that fill them
            from the project's data products, each product by its columns alone, and where it is deployed, with no user, no
            password and no key. It holds no ingest, no view and nothing of what a product computes, and it changes only when
            something in it does.
              legend-lite publish --model positions/ --data-space desk::Positions > positions-public.pure
            Whoever uses it keeps the file beside their own model and names it with --dependency (--dependency
            positions-public.pure), asks on their own deployment, and needs the right to read the product's views there.
            A data space gives what stands on data products. One that reaches an ingest, a view, a table or a runtime on the
            way is refused, with the way to it: put what others are to read in a data product. A column that takes more
            than its product's columns can say is refused by name too.
            Publish again when the product's columns or the classes change, and deploy the product first: the file says what
            the deployed views answer.
            Exits with 0 where the file is printed, 1 where it is refused, 2 where this command line is wrong.""";

    private PublishCommand() {
    }

    /** Whether {@code args} ask for a public file. */
    static boolean asked(String[] args) {
        return LoadCommand.word(args, "publish") < args.length;
    }

    /** The command {@code args} name, run: its file printed on {@code out}, why there is none on {@code err}, and the code
     *  the program ends with answered. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        int code = NOT_UNDERSTOOD;
        String why;
        try {
            ModelFiles model = new ModelFiles();
            List<String> dataSpaces = new ArrayList<>();
            int word = LoadCommand.word(args, "publish");
            for (int i = 0; i < args.length; i++) {
                String option = args[i];
                if (i == word) {
                    continue;
                }
                if (option.equals("--help") || option.equals("-h")) {
                    out.println(USAGE);
                    return PUBLISHED;
                }
                if (!option.equals("--data-space") && !ModelFiles.names(option)) {
                    throw new IllegalArgumentException("publish takes no " + option);
                }
                if (++i == args.length) {
                    throw new IllegalArgumentException(option + " names nothing");
                }
                if (!model.take(option, args[i])) {
                    dataSpaces.add(args[i]);
                }
            }
            model.neededBy("publish");
            code = REFUSED;
            out.print(PublicFile.of(model.project(), model.others(), dataSpaces));
            out.flush();
            return PUBLISHED;
        } catch (IOException | UncheckedIOException e) {
            why = e.toString();
        } catch (LegendCompileException | DataError | NotImplementedException | IllegalArgumentException e) {
            why = String.valueOf(e.getMessage());
        }
        err.println("ERROR: " + why + (code == NOT_UNDERSTOOD ? " (legend-lite publish --help)" : ""));
        return code;
    }
}
