package tv.dayi.ime;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dayi code table in the fcitx5 "table" text format:
 * comment lines starting with '#', header lines (Length=, KeyCode=), then "[Data]"
 * followed by "code<whitespace>value" lines. Codes starting with '&' name the root (字根)
 * of a key. Candidate order is file order.
 */
public final class DayiTable {

    public static final String DEFAULT_KEYS = ",./0123456789;abcdefghijklmnopqrstuvwxyz=";

    private final Map<String, List<String>> entries = new HashMap<>(20000);
    /** Every code that is the start of a longer code. */
    private final Set<String> prefixes = new HashSet<>(16000);
    private final Map<Character, String> roots = new HashMap<>();
    private int maxLength = 4;
    private String keyCode = DEFAULT_KEYS;

    private DayiTable() {}

    public static DayiTable load(InputStream in) throws IOException {
        return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    public static DayiTable parse(Reader reader) throws IOException {
        DayiTable t = new DayiTable();
        BufferedReader br = new BufferedReader(reader, 1 << 16);
        boolean inData = false;
        String line;
        while ((line = br.readLine()) != null) {
            if (!line.isEmpty() && line.charAt(0) == '﻿') line = line.substring(1);
            String s = line.trim();
            if (s.isEmpty() || (s.startsWith("#") && !inData)) continue;
            if (!inData) {
                if (s.equals("[Data]")) {
                    inData = true;
                } else if (s.startsWith("Length=")) {
                    try {
                        t.maxLength = Integer.parseInt(s.substring(7).trim());
                    } catch (NumberFormatException ignored) {
                        // keep default
                    }
                } else if (s.startsWith("KeyCode=")) {
                    t.keyCode = s.substring(8).trim();
                }
                continue;
            }
            int sp = indexOfWhitespace(s);
            if (sp <= 0) continue;
            String code = s.substring(0, sp);
            String value = s.substring(sp).trim();
            if (value.isEmpty()) continue;
            if (code.length() == 2 && code.charAt(0) == '&') {
                t.roots.put(code.charAt(1), value);
                continue;
            }
            List<String> list = t.entries.get(code);
            if (list == null) {
                list = new ArrayList<>(2);
                t.entries.put(code, list);
                for (int i = 1; i < code.length(); i++) t.prefixes.add(code.substring(0, i));
            }
            if (!list.contains(value)) list.add(value);
        }
        return t;
    }

    private static int indexOfWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return i;
        }
        return -1;
    }

    /** Candidates for an exact code, in table order; empty list if unknown. */
    public List<String> lookup(String code) {
        List<String> l = entries.get(code);
        return l == null ? Collections.<String>emptyList() : Collections.unmodifiableList(l);
    }

    /** True if the code has candidates and no longer code starts with it. */
    public boolean isFinal(String code) {
        return entries.containsKey(code) && !prefixes.contains(code);
    }

    public boolean isKey(char c) {
        return keyCode.indexOf(c) >= 0;
    }

    /** Root name for a key, or null. */
    public String root(char key) {
        return roots.get(key);
    }

    /** Typed code rendered as roots, e.g. "ad" -> "人日". Keys without a root show as is. */
    public String rootsFor(CharSequence code) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            String r = roots.get(c);
            sb.append(r != null ? r : String.valueOf(c));
        }
        return sb.toString();
    }

    public int maxLength() {
        return maxLength;
    }

    public int codeCount() {
        return entries.size();
    }

    public int rootCount() {
        return roots.size();
    }
}
