package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;
import com.javablocks.core.script.JbScript;
import com.javablocks.core.script.JbScript.ScriptException;
import com.javablocks.core.script.SceneScriptHost;

class ScriptingTest {

    @Test
    void functionsRecursionLoopsAndBuiltins() {
        JbScript script = new JbScript();
        Object returned = script.execute("""
                var total = 0
                var results = []

                func fib(n):
                    if n < 2:
                        return n
                    return fib(n - 1) + fib(n - 2)

                func classify(n):
                    if n < 0:
                        return "neg"
                    elif n == 0:
                        return "zero"
                    elif n < 10:
                        return "small"
                    else:
                        return "big"

                for i in range(1, 11):
                    if i % 2 == 0:
                        continue
                    if i > 7:
                        break
                    total += i

                append(results, classify(-3))
                append(results, classify(0))
                append(results, classify(5))
                append(results, classify(50))
                print("fib", fib(10))
                print("total", total)
                print("results", results)
                return total + fib(5)
                """);
        assertEquals(21, ((Number) returned).intValue());
        assertEquals(List.of("fib 55", "total 16", "results [\"neg\", \"zero\", \"small\", \"big\"]"), script.output());
        assertEquals(144.0, ((Number) script.call("fib", 12)).doubleValue(), 1.0e-6);
        assertEquals("neg", script.call("classify", -2.0));
        assertEquals("zero", script.call("classify", 0.0));
        assertEquals("small", script.call("classify", 9.0));
        assertEquals("big", script.call("classify", 25.0));
        assertEquals(16.0, script.getGlobal("total"));
    }

    @Test
    void stringsListsBooleansWhileAndScopes() {
        JbScript script = new JbScript();
        script.execute("""
                var xs = [1, 2, 3]
                xs[1] = 20
                xs[-1] = 30
                var label = "ab" * 3
                var n = 0
                while true:
                    n += 1
                    if n < 3:
                        continue
                    if n >= 5:
                        break
                print(len(label), label[1], xs[0] + xs[1] + xs[2], clamp(15, 0, 10), str(2.5))
                print(not false and (3 >= 3) or false)
                print(n, min(4, 2, 9), max(4, 2, 9), abs(-3.5), int("42"))
                var g = 10
                func shadow():
                    var g = 2
                    return g
                func bump():
                    g = g + 1
                    return g
                print(shadow(), g)
                print(bump(), g)
                """);
        assertEquals(List.of("6 b 51 10 2.5", "true", "5 2 9 3.5 42", "2 10", "11 11"), script.output());
        assertEquals(11.0, script.getGlobal("g"));
        assertEquals(0.5, ((Number) script.call("clamp", 0.5, 0.0, 1.0)).doubleValue(), 1.0e-6);
    }

    @Test
    void sceneHostBridgeSpawnsMovesAndRemovesNodes() {
        SceneTree tree = new SceneTree();
        JbScript script = new JbScript(new SceneScriptHost(tree));
        script.execute("""
                host("spawn_mesh", "Crate", "cube", "gold", 1, 2, 3)
                host("move", "Crate", 4, 5, 6)
                host("set_property", "Crate", "health", 50)
                if host("node_exists", "Crate"):
                    print("spawned", host("get_property", "Crate", "health"))
                host("spawn", "Marker", -1, 0, 2)
                """);
        Node crate = tree.getRoot().findNode("Crate");
        assertNotNull(crate);
        assertEquals(4f, crate.getTransform().position.x, 1.0e-5f);
        assertEquals(5f, crate.getTransform().position.y, 1.0e-5f);
        assertEquals(6f, crate.getTransform().position.z, 1.0e-5f);
        assertEquals("cube", crate.getString("mesh", ""));
        assertEquals("gold", crate.getString("material", ""));
        assertEquals(50f, crate.getFloat("health", 0f), 1.0e-5f);
        Node marker = tree.getRoot().findNode("Marker");
        assertNotNull(marker);
        assertEquals(-1f, marker.getTransform().position.x, 1.0e-5f);
        assertEquals(List.of("spawned 50"), script.output());
        assertEquals(1, ((Number) script.call("host", "spawn_count")).intValue());

        script.execute("host(\"remove\", \"Crate\")\n");
        assertTrue(crate.isQueuedForDeletion());
        tree.process(1f / 60f);
        assertNull(tree.getRoot().findNode("Crate"));
        assertFalse(script.execute("return host(\"node_exists\", \"Crate\")") instanceof Boolean b && b);
    }

    @Test
    void customNativesAndTopLevelReturn() {
        JbScript script = new JbScript();
        script.registerNative("double", args -> ((Number) args.get(0)).doubleValue() * 2.0);
        Object value = script.execute("""
                print(double(21))
                return double(5) + 1
                """);
        assertEquals(11.0, ((Number) value).doubleValue(), 1.0e-6);
        assertEquals(List.of("42"), script.output());
        assertEquals(14.0, ((Number) script.call("double", 7)).doubleValue(), 1.0e-6);
        script.clearOutput();
        assertTrue(script.output().isEmpty());
    }

    @Test
    void errorsAreReportedAndRunawayScriptsAreStopped() {
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = missing\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = 1 / 0\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("if true:\n    var a = 1\n  var b = 2\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("nope(1)\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("func f(a):\n    return a\nf()\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = \"unterminated\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = \"abc\" < 5\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("host(\"spawn\")\n"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = range(1000000)\n"));
        assertThrows(ScriptException.class, () -> new JbScript().call("missing"));
        assertThrows(ScriptException.class, () -> new JbScript().execute("var x = [1, 2]\nvar y = x[5]\n"));

        JbScript loop = new JbScript();
        loop.setMaxSteps(500);
        ScriptException budget = assertThrows(ScriptException.class, () -> loop.execute("""
                var i = 0
                while true:
                    i += 1
                """));
        assertTrue(budget.getMessage().contains("step limit"));
        assertThrows(IllegalArgumentException.class, () -> loop.setMaxSteps(0));
    }
}
