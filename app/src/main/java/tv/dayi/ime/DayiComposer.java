package tv.dayi.ime;

import java.util.Collections;
import java.util.List;

/** Composing state: typed code, candidate paging and the highlighted candidate. No Android deps. */
public final class DayiComposer {

    public static final int PAGE_SIZE = 10;

    private final DayiTable table;
    private final StringBuilder code = new StringBuilder();
    private List<String> candidates = Collections.emptyList();
    private int page;
    private int highlight; // index within the current page

    public DayiComposer(DayiTable table) {
        this.table = table;
    }

    public DayiTable table() {
        return table;
    }

    public boolean isComposing() {
        return code.length() > 0;
    }

    public String code() {
        return code.toString();
    }

    /** True when no further key can lead to another character, so only choosing is left. */
    public boolean isComplete() {
        return table.isFinal(code.toString());
    }

    public String roots() {
        return table.rootsFor(code);
    }

    /**
     * Appends a key to the code. Returns false if the char is not a code key.
     * At the max code length the key is swallowed (returns true, code unchanged).
     */
    public boolean append(char c) {
        if (!table.isKey(c)) return false;
        if (code.length() >= table.maxLength()) return true;
        code.append(c);
        refresh();
        return true;
    }

    public boolean backspace() {
        if (code.length() == 0) return false;
        code.setLength(code.length() - 1);
        refresh();
        return true;
    }

    public void clear() {
        code.setLength(0);
        refresh();
    }

    private void refresh() {
        candidates = code.length() == 0 ? Collections.<String>emptyList() : table.lookup(code.toString());
        page = 0;
        highlight = 0;
    }

    public List<String> allCandidates() {
        return candidates;
    }

    public int pageCount() {
        return (candidates.size() + PAGE_SIZE - 1) / PAGE_SIZE;
    }

    public int page() {
        return page;
    }

    public List<String> pageCandidates() {
        int from = page * PAGE_SIZE;
        if (from >= candidates.size()) return Collections.emptyList();
        return candidates.subList(from, Math.min(candidates.size(), from + PAGE_SIZE));
    }

    public int highlight() {
        return highlight;
    }

    public boolean nextPage() {
        if (page + 1 >= pageCount()) return false;
        page++;
        highlight = 0;
        return true;
    }

    public boolean prevPage() {
        if (page == 0) return false;
        page--;
        highlight = 0;
        return true;
    }

    /** Moves the highlight by delta, crossing page boundaries. */
    public void moveHighlight(int delta) {
        if (candidates.isEmpty()) return;
        int abs = page * PAGE_SIZE + highlight + delta;
        abs = Math.max(0, Math.min(candidates.size() - 1, abs));
        page = abs / PAGE_SIZE;
        highlight = abs % PAGE_SIZE;
    }

    /** Picks a candidate on the current page; returns it and clears the code, or null if out of range. */
    public String pick(int indexInPage) {
        List<String> p = pageCandidates();
        if (indexInPage < 0 || indexInPage >= p.size()) return null;
        String s = p.get(indexInPage);
        clear();
        return s;
    }

    public String pickHighlighted() {
        return pick(highlight);
    }

    public String pickFirst() {
        if (candidates.isEmpty()) return null;
        String s = candidates.get(0);
        clear();
        return s;
    }
}
