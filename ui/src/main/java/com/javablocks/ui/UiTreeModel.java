package com.javablocks.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * GL-free tree model backing {@link UiTreeView}: hierarchical entries with icons, optional badges,
 * expand/collapse state, live search filtering (matches ancestors are kept visible), and keyboard
 * selection navigation. The model is independent of JavaBlocks' scene graph so any tree can use it.
 */
public final class UiTreeModel {
    /** One node in the tree. */
    public static final class Entry {
        private final Object key;
        private String label;
        private String icon;
        private String badge;
        private final Entry parent;
        private final List<Entry> children = new ArrayList<>();
        private boolean expanded;

        private Entry(Object key, String label, String icon, String badge, Entry parent, boolean expanded) {
            this.key = key;
            this.label = label == null ? "" : label;
            this.icon = icon == null ? "" : icon;
            this.badge = badge == null ? "" : badge;
            this.parent = parent;
            this.expanded = expanded;
        }

        public Object key() {
            return key;
        }

        public String label() {
            return label;
        }

        public String icon() {
            return icon;
        }

        public String badge() {
            return badge;
        }

        public Entry parent() {
            return parent;
        }

        public List<Entry> children() {
            return Collections.unmodifiableList(children);
        }

        public boolean hasChildren() {
            return !children.isEmpty();
        }

        public boolean isExpanded() {
            return expanded;
        }

        public int depth() {
            int depth = 0;
            Entry cursor = parent;
            while (cursor != null) {
                depth++;
                cursor = cursor.parent;
            }
            return depth;
        }

        @Override
        public String toString() {
            return "Entry{" + label + "}";
        }
    }

    /** A single visible row produced by {@link #rows()}. */
    public record Row(Entry entry, int depth, boolean expanded, boolean hasChildren, boolean matchesFilter) {
    }

    private final List<Entry> roots = new ArrayList<>();
    private Entry selected;
    private String filter = "";

    public Entry addRoot(Object key, String label, String icon) {
        return addRoot(key, label, icon, "");
    }

    public Entry addRoot(Object key, String label, String icon, String badge) {
        Entry entry = new Entry(key, label, icon, badge, null, true);
        roots.add(entry);
        return entry;
    }

    public Entry addChild(Entry parent, Object key, String label, String icon) {
        return addChild(parent, key, label, icon, "");
    }

    public Entry addChild(Entry parent, Object key, String label, String icon, String badge) {
        if (parent == null) throw new IllegalArgumentException("parent required");
        if (!containsEntry(parent)) throw new IllegalArgumentException("parent does not belong to this tree");
        Entry entry = new Entry(key, label, icon, badge, parent, false);
        parent.children.add(entry);
        return entry;
    }

    /** Replaces the tree contents (selection and filter are reset). */
    public void clear() {
        roots.clear();
        selected = null;
        filter = "";
    }

    public List<Entry> roots() {
        return Collections.unmodifiableList(roots);
    }

    /** All entries in pre-order regardless of expansion or filter. */
    public List<Entry> all() {
        List<Entry> result = new ArrayList<>();
        for (Entry root : roots) collectAll(root, result);
        return Collections.unmodifiableList(result);
    }

    private static void collectAll(Entry entry, List<Entry> out) {
        out.add(entry);
        for (Entry child : entry.children) collectAll(child, out);
    }

    public int size() {
        return all().size();
    }

    public Entry findByKey(Object key) {
        for (Entry entry : all()) {
            if (Objects.equals(entry.key, key)) return entry;
        }
        return null;
    }

    public boolean contains(Entry entry) {
        return entry != null && containsEntry(entry);
    }

    private boolean containsEntry(Entry entry) {
        Entry cursor = entry;
        while (cursor.parent != null) cursor = cursor.parent;
        return roots.contains(cursor);
    }

    public void setLabel(Entry entry, String label) {
        if (containsEntry(entry)) entry.label = label == null ? "" : label;
    }

    public void setIcon(Entry entry, String icon) {
        if (containsEntry(entry)) entry.icon = icon == null ? "" : icon;
    }

    public void setBadge(Entry entry, String badge) {
        if (containsEntry(entry)) entry.badge = badge == null ? "" : badge;
    }

    public boolean isExpanded(Entry entry) {
        return containsEntry(entry) && entry.expanded;
    }

    public void setExpanded(Entry entry, boolean expanded) {
        if (!containsEntry(entry)) return;
        entry.expanded = expanded;
    }

    public void toggle(Entry entry) {
        if (!containsEntry(entry)) return;
        entry.expanded = !entry.expanded;
    }

    public void expandAll() {
        for (Entry entry : all()) entry.expanded = true;
    }

    public void collapseAll() {
        for (Entry entry : all()) entry.expanded = !entry.hasChildren();
    }

    /** Live, case-insensitive label filter. Blank clears filtering. */
    public void setFilter(String filter) {
        this.filter = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
    }

    public String filter() {
        return filter;
    }

    /** Visible rows in display order, honouring expansion and the active filter. */
    public List<Row> rows() {
        List<Row> result = new ArrayList<>();
        boolean filtering = !filter.isEmpty();
        for (Entry root : roots) collectRows(root, 0, filtering, false, result);
        return Collections.unmodifiableList(result);
    }

    private void collectRows(Entry entry, int depth, boolean filtering, boolean ancestorMatched, List<Row> out) {
        if (!filtering) {
            out.add(new Row(entry, depth, entry.expanded, entry.hasChildren(), false));
            if (entry.expanded) {
                for (Entry child : entry.children) collectRows(child, depth + 1, false, false, out);
            }
            return;
        }
        boolean match = entry.label.toLowerCase(Locale.ROOT).contains(filter);
        boolean qualifies = ancestorMatched || match || subtreeQualifies(entry);
        if (!qualifies) return;
        boolean showDescendants = ancestorMatched || match;
        boolean expanded = showDescendants || entry.expanded || hasQualifyingChild(entry);
        out.add(new Row(entry, depth, expanded, entry.hasChildren(), match));
        if (expanded) {
            for (Entry child : entry.children) collectRows(child, depth + 1, true, showDescendants, out);
        }
    }

    private boolean subtreeQualifies(Entry entry) {
        for (Entry child : entry.children) {
            if (child.label.toLowerCase(Locale.ROOT).contains(filter) || subtreeQualifies(child)) return true;
        }
        return false;
    }

    private boolean hasQualifyingChild(Entry entry) {
        for (Entry child : entry.children) {
            if (child.label.toLowerCase(Locale.ROOT).contains(filter) || subtreeQualifies(child)) return true;
        }
        return false;
    }

    public Entry selected() {
        return selected;
    }

    /** Selects an entry only if it is currently visible (not hidden by collapse or filter). */
    public boolean select(Entry entry) {
        if (entry == null) {
            selected = null;
            return true;
        }
        if (rowIndexOf(entry) < 0) return false;
        selected = entry;
        return true;
    }

    public void clearSelection() {
        selected = null;
    }

    /** Index of {@code entry} among {@link #rows()}, or -1 when hidden. */
    public int rowIndexOf(Entry entry) {
        if (entry == null) return -1;
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).entry == entry) return i;
        }
        return -1;
    }

    public int selectedRowIndex() {
        return rowIndexOf(selected);
    }

    /**
     * Moves selection by {@code delta} rows among the visible rows, wrapping at both ends. When
     * nothing visible is selected this selects the first (delta >= 0) or last (delta < 0) row.
     */
    public boolean moveSelection(int delta) {
        List<Row> visible = rows();
        if (visible.isEmpty()) return false;
        int index = selectedRowIndex();
        int next;
        if (index < 0) {
            next = delta < 0 ? visible.size() - 1 : 0;
        } else {
            next = Math.floorMod(index + delta, visible.size());
        }
        selected = visible.get(next).entry;
        return true;
    }

    /** Arrow-Left behaviour: collapse an expanded node, otherwise jump to its parent. */
    public boolean collapseOrSelectParent() {
        if (selected == null) return moveSelection(1);
        if (selected.hasChildren() && isFilterInactiveCollapsedCandidate(selected)) {
            selected.expanded = false;
            return true;
        }
        if (selected.parent != null) {
            selected = selected.parent;
            return true;
        }
        return false;
    }

    private boolean isFilterInactiveCollapsedCandidate(Entry entry) {
        return filter.isEmpty() && entry.expanded;
    }

    /** Arrow-Right behaviour: expand a collapsed node, otherwise move to its first child. */
    public boolean expandOrSelectFirstChild() {
        if (selected == null) return moveSelection(1);
        if (!selected.hasChildren()) return false;
        if (filter.isEmpty() && !selected.expanded) {
            selected.expanded = true;
            return true;
        }
        Entry first = selected.children.get(0);
        if (rowIndexOf(first) >= 0) {
            selected = first;
            return true;
        }
        return false;
    }

    /** Expands the selected entry if collapsed, collapsing it when it is already expanded. */
    public boolean toggleSelected() {
        if (selected == null || !selected.hasChildren() || !filter.isEmpty()) return false;
        selected.expanded = !selected.expanded;
        return true;
    }
}
