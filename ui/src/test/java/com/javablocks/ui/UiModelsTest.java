package com.javablocks.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.javablocks.ui.UiToastQueue.Level;
import com.javablocks.ui.UiTreeModel.Entry;
import com.javablocks.ui.UiTreeModel.Row;

class UiModelsTest {

    // ---- UiTreeModel ----------------------------------------------------------------------------

    private UiTreeModel sampleTree() {
        UiTreeModel tree = new UiTreeModel();
        Entry root = tree.addRoot("root", "Studio Showcase", "scene", "SCENE");
        Entry env = tree.addChild(root, "env", "Environment", "folder", "3");
        tree.addChild(env, "floor", "Floor", "cube").toString();
        tree.addChild(env, "orb", "GoldOrb", "sphere");
        Entry lights = tree.addChild(root, "lights", "Lights", "light");
        tree.addChild(lights, "sun", "Sun", "light");
        return tree;
    }

    @Test
    void treeRowsRespectExpansionAndDepth() {
        UiTreeModel tree = sampleTree();
        assertEquals(6, tree.size(), "root + 2 children + 3 descendants");
        List<Row> rows = tree.rows();
        assertEquals(3, rows.size(), "root expanded by default, children collapsed");
        assertEquals("Studio Showcase", rows.get(0).entry().label());
        assertEquals(0, rows.get(0).depth());
        assertTrue(rows.get(0).expanded());
        assertTrue(rows.get(0).hasChildren());
        assertFalse(rows.get(1).expanded());
        assertEquals(1, rows.get(1).depth());
        assertEquals("SCENE", rows.get(0).entry().badge());

        Entry env = tree.findByKey("env");
        tree.toggle(env);
        rows = tree.rows();
        assertEquals(5, rows.size());
        assertEquals("Floor", rows.get(2).entry().label());
        assertEquals(2, rows.get(2).depth());
        assertEquals("GoldOrb", rows.get(3).entry().label());
        assertEquals("Lights", rows.get(4).entry().label());

        tree.collapseAll();
        assertEquals(1, tree.rows().size(), "only root remains when all collapsed");
        assertFalse(tree.rows().get(0).expanded());
        tree.expandAll();
        assertEquals(6, tree.rows().size());
        assertFalse(tree.findByKey("orb").hasChildren());
        assertEquals(2, tree.findByKey("orb").depth());
    }

    @Test
    void treeFilterKeepsAncestorsAndAutoExpandsMatches() {
        UiTreeModel tree = sampleTree();
        tree.setFilter("  ORB ");
        assertEquals("orb", tree.filter());
        List<Row> rows = tree.rows();
        assertEquals(3, rows.size(), "root + Environment + GoldOrb");
        assertEquals("Studio Showcase", rows.get(0).entry().label());
        assertTrue(rows.get(0).expanded(), "ancestors expand to reveal the match");
        assertEquals("Environment", rows.get(1).entry().label());
        assertTrue(rows.get(1).expanded());
        assertEquals("GoldOrb", rows.get(2).entry().label());
        assertTrue(rows.get(2).matchesFilter());
        assertFalse(rows.get(0).matchesFilter());

        tree.setFilter("light");
        rows = tree.rows();
        assertEquals(3, rows.size(), "root + Lights + Sun");
        assertEquals("Lights", rows.get(1).entry().label());
        assertTrue(rows.get(1).matchesFilter());
        assertEquals("Sun", rows.get(2).entry().label());
        assertFalse(rows.get(2).matchesFilter(), "descendants of a match stay visible for context but are not matches");

        tree.setFilter("nothing-here");
        assertTrue(tree.rows().isEmpty());
        tree.setFilter("");
        assertEquals(3, tree.rows().size(), "original expansion state restored after clearing filter");
    }

    @Test
    void treeSelectionNavigationAndVisibility() {
        UiTreeModel tree = sampleTree();
        tree.expandAll();
        assertEquals(6, tree.rows().size());
        Entry env = tree.findByKey("env");
        Entry orb = tree.findByKey("orb");
        assertTrue(tree.select(orb));
        assertEquals(3, tree.selectedRowIndex());
        assertTrue(tree.moveSelection(1));
        assertEquals("lights", tree.selected().key());
        assertTrue(tree.moveSelection(1));
        assertEquals("sun", tree.selected().key());
        assertTrue(tree.moveSelection(1), "wraps to the first row");
        assertEquals("root", tree.selected().key());
        assertTrue(tree.moveSelection(-1), "wraps to the last row");
        assertEquals("sun", tree.selected().key());

        // Collapsing hides descendants and blocks selecting them.
        Entry root = tree.findByKey("root");
        tree.select(root);
        assertTrue(tree.collapseOrSelectParent(), "Left collapses expanded root");
        assertFalse(tree.isExpanded(root));
        tree.setExpanded(env, false);
        assertFalse(tree.select(orb), "hidden entry cannot be selected");
        assertEquals(root, tree.selected(), "selection stays on the visible root");
        assertTrue(tree.expandOrSelectFirstChild(), "Right expands collapsed root");
        assertTrue(tree.isExpanded(root));
        assertEquals(root, tree.selected());
        assertTrue(tree.expandOrSelectFirstChild(), "Right on expanded root moves to first child");
        assertEquals("env", tree.selected().key());
        assertTrue(tree.expandOrSelectFirstChild(), "Right expands collapsed env");
        assertTrue(tree.isExpanded(env));
        assertEquals("env", tree.selected().key());
        assertTrue(tree.expandOrSelectFirstChild(), "Right again moves to first child");
        assertEquals("floor", tree.selected().key());
        assertFalse(tree.expandOrSelectFirstChild(), "leaf has no child");
        assertFalse(tree.toggleSelected(), "leaf cannot toggle");

        tree.select(tree.findByKey("lights"));
        tree.setExpanded(tree.findByKey("lights"), true);
        tree.select(tree.findByKey("lights"));
        assertTrue(tree.toggleSelected());
        assertFalse(tree.isExpanded(tree.findByKey("lights")));
        assertTrue(tree.collapseOrSelectParent(), "Left on collapsed node jumps to parent");
        assertEquals("root", tree.selected().key());
        tree.clearSelection();
        assertNull(tree.selected());
        assertTrue(tree.moveSelection(1));
        assertNotNull(tree.selected());
    }

    @Test
    void treeMutationAndValidation() {
        UiTreeModel tree = sampleTree();
        Entry env = tree.findByKey("env");
        tree.setLabel(env, "World");
        tree.setIcon(env, "layers");
        tree.setBadge(env, "NEW");
        assertEquals("World", env.label());
        assertEquals("layers", env.icon());
        assertEquals("NEW", env.badge());
        assertEquals("World", env.toString().replace("Entry{", "").replace("}", ""));

        // Entries from a different tree cannot be attached.
        UiTreeModel other = new UiTreeModel();
        Entry foreign = other.addRoot("x", "X", "cube");
        assertThrows(IllegalArgumentException.class, () -> tree.addChild(foreign, "y", "Y", "cube"));
        assertThrows(IllegalArgumentException.class, () -> tree.addChild(null, "y", "Y", "cube"));
        assertEquals(1, other.size());
        tree.setLabel(foreign, "ignored");
        assertEquals("X", foreign.label(), "foreign entries are ignored");

        tree.clear();
        assertEquals(0, tree.size());
        assertTrue(tree.rows().isEmpty());
    }

    // ---- UiToastQueue ---------------------------------------------------------------------------

    @Test
    void toastQueueExpiresByTime() {
        UiToastQueue queue = new UiToastQueue();
        UiToastQueue.Toast info = queue.show(Level.INFO, "Scene loaded");
        assertEquals("Info", info.title());
        assertEquals(Level.INFO.defaultDuration(), info.duration(), 1.0e-5f);
        assertEquals(1, queue.size());
        assertTrue(info.progress() == 0f);

        queue.tick(1.0f);
        assertEquals(Level.INFO.defaultDuration() - 1.0f, info.remaining(), 1.0e-5f);
        assertTrue(info.progress() > 0.2f && info.progress() < 0.4f);
        queue.tick(-5f);
        assertEquals(Level.INFO.defaultDuration() - 1.0f, info.remaining(), 1.0e-5f, "negative deltas ignored");
        queue.tick(100f);
        assertTrue(queue.isEmpty());
        assertEquals(1f, info.progress(), 1.0e-5f);
    }

    @Test
    void toastQueueBoundsVisibleToastsAndDismisses() {
        UiToastQueue queue = new UiToastQueue(2);
        UiToastQueue.Toast first = queue.show(Level.INFO, "One");
        UiToastQueue.Toast second = queue.show(Level.SUCCESS, "Saved", "Scene saved to disk", 2f);
        assertEquals("Saved", second.title());
        assertEquals(2f, second.duration(), 1.0e-5f);
        UiToastQueue.Toast third = queue.show(Level.ERROR, "Boom");
        assertEquals(2, queue.size());
        assertNull(queue.find(first.id()), "oldest toast evicted when over capacity");
        assertNotNull(queue.find(second.id()));
        assertEquals(second.id(), queue.current().id());
        assertTrue(third.id() > second.id());

        queue.tick(2.0f);
        assertEquals(1, queue.size(), "second toast expires at 2s while error toast (6s) stays");
        assertEquals(third.id(), queue.current().id());

        assertTrue(queue.dismiss(third.id()));
        assertFalse(queue.dismiss(third.id()));
        assertTrue(queue.isEmpty());

        queue.show(Level.WARNING, "Careful");
        queue.show(Level.WARNING, "Careful 2");
        assertTrue(queue.dismissCurrent());
        assertEquals(1, queue.size());
        queue.clear();
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.active().size());
    }

    @Test
    void toastQueueDefaultsAndValidation() {
        UiToastQueue queue = new UiToastQueue();
        UiToastQueue.Toast toast = queue.show(Level.SUCCESS, "  ", "Done", 0f);
        assertEquals("Success", toast.title(), "blank title falls back to level default");
        assertEquals(Level.SUCCESS.defaultDuration(), toast.duration(), 1.0e-5f);
        assertEquals("Done", toast.message());
        assertThrows(IllegalArgumentException.class, () -> queue.show(null, "x"));
        assertThrows(IllegalArgumentException.class, () -> new UiToastQueue(0));
        assertEquals("check", Level.SUCCESS.icon());
        assertNotNull(queue.show(Level.WARNING, null).message());
        assertFalse(queue.dismiss((UiToastQueue.Toast) null));
    }

    // ---- UiCommandPalette -----------------------------------------------------------------------

    private UiCommandPalette samplePalette(AtomicInteger counter) {
        UiCommandPalette palette = new UiCommandPalette();
        palette.add("save", "Save Scene", "File", "Ctrl+S", "save", () -> counter.incrementAndGet());
        palette.add("new", "New Scene", "File", "Ctrl+N", "plus", counter::incrementAndGet);
        palette.add("play", "Play / Resume", "Scene", "", "play", counter::incrementAndGet);
        palette.add("pause", "Pause", "Scene", "", "pause", counter::incrementAndGet);
        palette.add("stop", "Stop", "Scene", "", "stop", counter::incrementAndGet);
        palette.add("undo", "Undo", "Edit", "Ctrl+Z", "undo", counter::incrementAndGet);
        palette.add("redo", "Redo", "Edit", "Ctrl+Y", "redo", counter::incrementAndGet);
        palette.add("theme", "Toggle Light / Dark Theme", "View", "", "settings", counter::incrementAndGet);
        palette.add("palette", "Command Palette", "View", "Ctrl+K", "search", counter::incrementAndGet);
        return palette;
    }

    @Test
    void paletteRanksTitleMatchesAndSupportsFuzzyTokens() {
        UiCommandPalette palette = samplePalette(new AtomicInteger());
        assertEquals(9, palette.commands().size());
        assertEquals(9, palette.filtered().size(), "empty query lists every command in registration order");
        assertEquals("save", palette.selected().id());

        palette.setQuery("play");
        assertEquals("play", palette.filtered().get(0).id());

        palette.setQuery("undo");
        assertEquals("undo", palette.filtered().get(0).id());
        assertEquals(1, palette.filtered().size());

        palette.setQuery("scene");
        List<String> ids = palette.filtered().stream().map(UiCommandPalette.Command::id).toList();
        assertTrue(ids.contains("save") && ids.contains("new") && ids.contains("play"));
        assertEquals("new", ids.get(0), "title match outranks category-only match; earliest title hit ranks first");

        palette.setQuery("new scene");
        assertEquals("new", palette.filtered().get(0).id());
        assertFalse(palette.filtered().stream().anyMatch(c -> c.id().equals("play")),
                "every token must match: 'new' is missing from Play / Resume");

        palette.setQuery("  PL   "); // case-insensitive prefix/substring
        assertEquals("play", palette.filtered().get(0).id(), "title prefix outranks mid-title substring");
        assertTrue(palette.filtered().stream().anyMatch(c -> c.id().equals("palette")));

        palette.setQuery("sv"); // fuzzy subsequence: s-a-v-e
        assertEquals("save", palette.filtered().get(0).id());
        palette.setQuery("zzzz");
        assertTrue(palette.filtered().isEmpty());
        assertNull(palette.selected());
        palette.moveSelection(1); // no-op without matches
        assertNull(palette.executeSelected());
        palette.setQuery("");
        assertEquals(9, palette.filtered().size());
    }

    @Test
    void paletteNavigationAndExecution() {
        AtomicInteger runs = new AtomicInteger();
        UiCommandPalette palette = samplePalette(runs);
        assertFalse(palette.isOpen());
        palette.open();
        assertTrue(palette.isOpen());
        assertEquals("", palette.query());
        palette.moveSelection(-1);
        assertEquals("palette", palette.selected().id(), "wraps to last");
        palette.moveSelection(1);
        assertEquals("save", palette.selected().id(), "wraps to first");
        palette.setSelectedIndex(3);
        assertEquals("pause", palette.selected().id());
        palette.setSelectedIndex(12);
        assertEquals(3, palette.selectedIndex(), "wraps index into range (12 mod 9)");

        palette.setQuery("save");
        UiCommandPalette.Command executed = palette.executeSelected();
        assertNotNull(executed);
        assertEquals("save", executed.id());
        assertEquals(1, runs.get());
        assertFalse(palette.isOpen(), "executing closes the palette");
        assertTrue(palette.execute("new"));
        assertEquals(2, runs.get());
        assertFalse(palette.execute("does-not-exist"));
        assertEquals(2, runs.get());

        // Reopening resets the query and selection.
        palette.open();
        assertEquals("", palette.query());
        assertEquals(9, palette.filtered().size());
        palette.close();
        assertFalse(palette.isOpen());

        // Null action entries are safe to run and can be removed.
        palette.add("display", "Display Only", "", "", "", null);
        palette.execute("display");
        assertTrue(palette.remove("display"));
        assertFalse(palette.remove("display"));
    }

    @Test
    void paletteValidationAndScoring() {
        UiCommandPalette palette = new UiCommandPalette();
        palette.add("a", "Alpha", null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> palette.add("a", "Duplicate", "", "", "", null));
        assertThrows(IllegalArgumentException.class, () -> palette.add("", "No id", "", "", "", null));
        assertThrows(IllegalArgumentException.class, () -> palette.add("b", " ", "", "", "", null));
        assertThrows(IllegalArgumentException.class, () -> palette.add((UiCommandPalette.Command) null));

        UiCommandPalette.Command alpha = palette.commands().get(0);
        assertEquals("", alpha.category());
        assertEquals("", alpha.shortcut());
        assertEquals(0, UiCommandPalette.score(alpha, ""));
        assertTrue(UiCommandPalette.score(alpha, "alp") > UiCommandPalette.score(alpha, "lph"));
        assertEquals(-1, UiCommandPalette.score(alpha, "zzz"));
        assertEquals(-1, UiCommandPalette.score(null, "a"));
        assertTrue(new UiCommandPalette.Command("x", "Plain", "Cat", "Ctrl+X", "code", null).icon().equals("code"));
    }
}
