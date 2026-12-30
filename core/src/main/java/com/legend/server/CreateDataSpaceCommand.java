// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.Compiler;
import com.legend.error.DataError;
import com.legend.error.LegendCompileException;
import com.legend.error.NotImplementedException;
import com.legend.json.Json;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** The server program's {@code create-data-space}: a data product's first classes, their mapping and a data space on them,
 *  written from its columns ({@link ModelChanges#createDataSpace}) as a file of the project, and the product given the group
 *  that names them. It opens no database. */
final class CreateDataSpaceCommand {

    static final int WRITTEN = 0;
    static final int REFUSED = 1;
    static final int NOT_UNDERSTOOD = 2;

    /** What stands between two files of a project read as one text: each starts as a file does. */
    private static final String BETWEEN = "\n###Pure\n";

    static final String USAGE = """
            legend-lite create-data-space --model PATH... [--dependency PATH]... --product NAME --data-space NAME --to FILE
                                          [--help]
              --model PATH         the project: a .pure file, or a folder with every .pure file under it; repeatable
            """ + ModelFiles.DEPENDENCY_USAGE + """
              --product NAME       the data product to write classes for: trades::Desk
              --data-space NAME    the data space to write, trades::Positions; the rest goes in packages beside it
              --to FILE            the new file to write them in; one that is there is not written over
            For a data product that has no classes yet: writes FILE, with a class for each of its access points that takes no
            parameters, every column a property, the mapping that fills them from the product, and a data space on them, which
            legend-lite publish gives to other teams. The data space names the product, so the product is given an access point
            group that names the mapping: that is put in the project's own file, and nothing else in it is changed. A product
            that has such a group already is left as it is, and FILE holds the data space alone.
              legend-lite create-data-space --model desk/ --product desk::Book --data-space desk::Positions --to desk/positions.pure
            It is a start, to edit: name the classes for one of their rows, take out what others need not see, and relate one
            class to another. A project that has these classes already is refused, and then nothing is written.
            Exits with 0 where the files are written, 1 where it is refused, 2 where this command line is wrong. Says which files
            it wrote, what it put in the product, and what was left out.""";

    private CreateDataSpaceCommand() {
    }

    /** Whether {@code args} ask for a data space. */
    static boolean asked(String[] args) {
        return LoadCommand.word(args, "create-data-space") < args.length;
    }

    /** The command {@code args} name, run: what it wrote said on {@code out}, why it wrote nothing on {@code err}, and the code
     *  the program ends with answered. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        int code = NOT_UNDERSTOOD;
        String why;
        try {
            ModelFiles model = new ModelFiles();
            Map<String, String> once = new LinkedHashMap<>();
            int word = LoadCommand.word(args, "create-data-space");
            for (int i = 0; i < args.length; i++) {
                String option = args[i];
                if (i == word) {
                    continue;
                }
                if (option.equals("--help") || option.equals("-h")) {
                    out.println(USAGE);
                    return WRITTEN;
                }
                if (!List.of("--product", "--data-space", "--to").contains(option) && !ModelFiles.names(option)) {
                    throw new IllegalArgumentException("create-data-space takes no " + option);
                }
                if (++i == args.length) {
                    throw new IllegalArgumentException(option + " names nothing");
                }
                if (!model.take(option, args[i]) && once.put(option, args[i]) != null) {
                    throw new IllegalArgumentException("create-data-space takes one " + option);
                }
            }
            model.neededBy("create-data-space");
            String product = once.get("--product");
            String space = once.get("--data-space");
            String to = once.get("--to");
            if (product == null || space == null || to == null) {
                throw new IllegalArgumentException("create-data-space needs --product, --data-space and --to");
            }
            if (DiagramService.packageOf(space).isEmpty()) {
                throw new IllegalArgumentException("--data-space " + space + " names no package: my::package::Name");
            }
            code = REFUSED;
            if (Files.exists(Path.of(to))) {
                throw new IllegalArgumentException("--to " + to + " is there already: name a new file");
            }
            // an error of the project's names its file
            model.compiled();
            List<Compiler.ModelSource> project = model.project();
            Map<String, Object> made = ModelChanges.createDataSpace((Json.Obj) Json.of(Map.of("project", Map.of("_type", "text",
                    "code", project.stream().map(Compiler.ModelSource::text).collect(Collectors.joining(BETWEEN))), "package",
                    DiagramService.packageOf(space), "dataSpace", Map.of("name", DiagramService.simpleName(space), "product",
                            product), "dependencies", model.others().stream().map(Compiler.ModelSource::text).toList())));
            Files.writeString(Path.of(to), newFile((List<?>) Objects.requireNonNull(made.get("changes")), product),
                    StandardOpenOption.CREATE_NEW);
            out.println("wrote " + to);
            if (made.get("project") instanceof String changed) {
                Compiler.ModelSource its = changed(project, changed);
                try {
                    Files.writeString(Path.of(its.name()), its.text());
                } catch (IOException e) {
                    Files.deleteIfExists(Path.of(to));
                    throw e;
                }
                out.println("changed " + its.name());
            }
            ((List<?>) Objects.requireNonNull(made.get("notes"))).forEach(out::println);
            return WRITTEN;
        } catch (IOException | UncheckedIOException e) {
            why = e.toString();
        } catch (LegendCompileException | DataError | NotImplementedException | IllegalArgumentException e) {
            why = String.valueOf(e.getMessage());
        }
        err.println("ERROR: " + why + (code == NOT_UNDERSTOOD ? " (legend-lite create-data-space --help)" : ""));
        return code;
    }

    /** What is new among {@code changes} as one file; of what the project has, only {@code product} is changed. */
    private static String newFile(List<?> changes, String product) {
        List<String> files = new ArrayList<>();
        for (Object change : changes) {
            Map<?, ?> file = (Map<?, ?>) change;
            if ("CREATE".equals(file.get("type"))) {
                String text = String.valueOf(file.get("pureCode"));
                files.add(text.startsWith("###") ? text : "###Pure\n" + text);
            } else if (!product.equals(file.get("path"))) {
                throw new IllegalArgumentException(file.get("path") + " is already in the project: name the data space in a"
                        + " package of its own");
            }
        }
        return String.join("\n", files);
    }

    /** The one file of {@code project} whose text is another in {@code changed}, all of them joined, as it is there. */
    private static Compiler.ModelSource changed(List<Compiler.ModelSource> project, String changed) {
        int from = 0;
        int after = project.stream().mapToInt(s -> s.text().length() + BETWEEN.length()).sum();
        for (Compiler.ModelSource s : project) {
            after -= s.text().length() + BETWEEN.length();
            if (!(changed + BETWEEN).startsWith(s.text() + BETWEEN, from)) {
                return new Compiler.ModelSource(s.name(), changed.substring(from, changed.length() - after));
            }
            from += s.text().length() + BETWEEN.length();
        }
        throw new IllegalStateException("no file of the project is changed");
    }
}
