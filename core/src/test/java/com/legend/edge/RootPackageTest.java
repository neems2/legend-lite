// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.edge;

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An element with no package is the root package's, a declaration like any other: legend-pure compiles it, and adds the
 * root to the packages a bare call searches (FunctionExpressionMatcher). legend-engine refuses it ("Element package is
 * required"), so the editions that hold its checks do too.
 */
@DisplayName("the root package's functions are declarations: their bodies checked, every bare call sees them")
class RootPackageTest {

    private static String failures(Edition edition, String model) {
        return String.join("\n", Compiler.compileFailures(model, edition).stream().map(RuntimeException::getMessage).toList());
    }

    private static void compiles(String model) {
        assertEquals("", failures(Edition.PURE, model), model);
    }

    @Test
    void itsBodyIsChecked() {
        String model = "function foo(): Integer[1] { 'a' }";
        String said = "in function 'foo': declares return type Integer but body returns String (expected Integer, got String)";
        assertEquals(said, failures(Edition.PURE, model));
        for (Edition edition : List.of(Edition.LITE, Edition.ENGINE)) {
            assertEquals("Element package is required\n" + said, failures(edition, model), edition.name());
        }
    }

    @Test
    void aBareCallFindsItFromAnyPackage() {
        compiles("function foo(s: String[1]): String[1] { $s + 'x' }\nfunction a::g(): String[1] { foo('y') }");
        compiles("Class A { v: Integer[1]; }\nfunction foo(x: A[1]): Integer[1] { $x.v }\n"
                + "function a::g(x: A[1]): Integer[1] { foo($x) }");
        compiles("function foo(s: String[1]): String[1] { 'root' }\nfunction a::foo(i: Integer[1]): Integer[1] { $i }\n"
                + "function a::g(): String[1] { foo('y') }\nfunction a::h(): Integer[1] { foo(1) }");
    }

    @Test
    void besideThePlatformsOfItsNameTheArgumentsPick() {
        compiles("function sum(s: String[1]): String[1] { $s }\nfunction a::own(): String[1] { sum('q') }\n"
                + "function a::platforms(): Integer[1] { [1, 2]->sum() }");
        // an operator, and a language form, of its name stay the platform's
        compiles("Class a::M { v: Integer[1]; }\nfunction plus(x: a::M[1], y: a::M[1]): Integer[1] { $x.v + $y.v }\n"
                + "function a::own(m: a::M[1]): Integer[1] { plus($m, $m) }\nfunction a::platforms(): Integer[1] { 1 + 2 }");
        compiles("function filter(s: String[1]): String[1] { $s }\n"
                + "function a::platforms(): Integer[*] { [1, 2]->filter(x|$x > 1) }");
    }
}
