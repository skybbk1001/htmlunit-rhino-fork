package org.mozilla.javascript;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.concurrent.Executors;

class JSDescriptorNamesTest {
    private static Script compile(int count) {
        try (var cx = Context.enter()) {
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setInterpretedMode(true);
            var source = new StringBuilder("var result = f0(); var unassigned;\n");
            for (int i = 0; i < count; i++) {
                source.append("function f" + i + "(){return " + i + ";}\n");
            }
            source.append("var alias = function inner(){}; function f0(){return 42;} result;");
            return cx.compileString(source.toString(), "library", 1, null);
        }
    }

    @Test
    void onlyDeclarationsBlockVariableInitialization() {
        for (int count : new int[] {1, 13, 14, 15, 512}) {
            var desc = compile(count).getDescriptor();
            for (int i = 0; i < count; i++) {
                assertFalse(desc.hasFunctionNamed("f" + i));
            }
            assertTrue(desc.hasFunctionNamed("inner"));
            assertTrue(desc.hasFunctionNamed("alias"));
            assertTrue(desc.hasFunctionNamed("unassigned"));
            assertTrue(desc.hasFunctionNamed("F0"));
        }
    }

    @Test
    void concurrentExecutionsKeepHoistingAndLastDeclarationWins() throws Exception {
        var script = compile(128);
        var pool = Executors.newFixedThreadPool(4);
        try {
            var results =
                    pool.invokeAll(
                            java.util.Collections.nCopies(
                                    12,
                                    () -> {
                                        try (var cx = Context.enter()) {
                                            cx.setLanguageVersion(Context.VERSION_ES6);
                                            var scope = cx.initStandardObjects();
                                            var result = script.exec(cx, scope);
                                            assertTrue(scope.has("unassigned", scope));
                                            return Context.toString(result);
                                        }
                                    }));
            for (var result : results) assertEquals("42", result.get());
        } finally {
            pool.shutdownNow();
        }
    }
}
