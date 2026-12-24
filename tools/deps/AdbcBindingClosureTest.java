package com.legend.tools.deps;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.testing.Runfile;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * THE ADBC BINDING STANDS ON //base ALONE (2026-12-20). {@code //adbc} is ADBC's C interface through java.lang.foreign,
 * the one binding core's sessions read a database through: it reaches no database's jar (a driver is a library loaded
 * from a path, its entry point named) and nothing of core's. The closure is Bazel's own answer (a genquery in this
 * package, NullAway subtracted as for the framer's).
 */
class AdbcBindingClosureTest {

    @Test
    void theBindingStandsOnBaseAlone() throws IOException {
        List<String> deps = Files.readAllLines(Runfile.property("closure.adbc_closure")).stream()
                .filter(l -> !l.isBlank()).sorted().toList();
        assertEquals(List.of("//adbc:adbc", "//base:base"), deps,
                "the ADBC binding reaches a library beyond //base: core stands on it");
    }
}
