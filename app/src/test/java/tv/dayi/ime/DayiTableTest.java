package tv.dayi.ime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Test;

public class DayiTableTest {

    private static DayiTable table;

    @BeforeClass
    public static void load() throws Exception {
        File f = new File("src/main/assets/dayi3.txt");
        if (!f.exists()) f = new File("app/src/main/assets/dayi3.txt");
        try (InputStream in = new FileInputStream(f)) {
            table = DayiTable.load(in);
        }
    }

    @Test
    public void headerParsed() {
        assertEquals(4, table.maxLength());
        assertTrue(table.isKey('a'));
        assertTrue(table.isKey(','));
        assertTrue(table.isKey('='));
        assertFalse(table.isKey('A'));
        assertFalse(table.isKey('\''));
        assertTrue(table.codeCount() > 10000);
    }

    @Test
    public void codeAGivesRen() {
        List<String> c = table.lookup("a");
        assertTrue(c.contains("人"));
        assertEquals("人", c.get(0)); // file order
    }

    @Test
    public void rootsMap() {
        assertEquals(40, table.rootCount());
        assertEquals("人", table.root('a'));
        assertEquals("力", table.root(','));
        assertEquals("言", table.root('1'));
        assertEquals("心", table.root('z'));
        assertEquals("人日", table.rootsFor("ad"));
        assertNull(table.root('='));
    }

    @Test
    public void rootLinesAreNotCandidates() {
        assertTrue(table.lookup("&a").isEmpty());
    }

    @Test
    public void unknownCodeHasNoCandidates() {
        assertTrue(table.lookup("zzzz").isEmpty());
        assertTrue(table.lookup("").isEmpty());
        assertTrue(table.lookup("hello").isEmpty());
    }

    @Test
    public void punctuationCode() {
        List<String> c = table.lookup("=");
        assertTrue(c.contains("。"));
        assertTrue(c.contains("，"));
    }

    @Test
    public void composerFourKeyLimit() {
        DayiComposer c = new DayiComposer(table);
        for (char ch : "abcde".toCharArray()) assertTrue(c.append(ch));
        assertEquals("abcd", c.code());
        assertFalse(c.append('A'));
        assertTrue(c.backspace());
        assertEquals("abc", c.code());
        c.clear();
        assertFalse(c.isComposing());
        assertFalse(c.backspace());
    }

    @Test
    public void composerPickAndPaging() {
        DayiComposer c = new DayiComposer(table);
        c.append('a');
        assertEquals("人", c.pageCandidates().get(0));
        assertEquals("人", c.pick(0));
        assertFalse(c.isComposing());

        // find a code with more than one page of candidates
        c.append('=');
        int total = c.allCandidates().size();
        assertTrue(total > DayiComposer.PAGE_SIZE);
        assertTrue(c.nextPage());
        assertEquals(c.allCandidates().get(DayiComposer.PAGE_SIZE), c.pageCandidates().get(0));
        c.moveHighlight(-1);
        assertEquals(0, c.page());
        assertEquals(DayiComposer.PAGE_SIZE - 1, c.highlight());
        assertNull(c.pick(99));
        assertTrue(c.isComposing());
    }

    @Test
    public void completeOnlyWhenNoLongerCodeExists() throws Exception {
        DayiTable t = DayiTable.parse(new StringReader("KeyCode=abc\n[Data]\na 一\nabc 二\nabc 三\n"));
        DayiComposer c = new DayiComposer(t);
        assertFalse(c.isComplete());
        c.append('a');
        assertFalse(c.isComplete()); // has a candidate, but "abc" can still follow
        c.append('b');
        assertFalse(c.isComplete()); // no candidates yet
        c.append('c');
        assertTrue(c.isComplete());
        c.append('a');
        assertFalse(c.isComplete()); // unknown code
        c.backspace();
        assertTrue(c.isComplete());
        c.pick(1);
        assertFalse(c.isComplete());
    }

    @Test
    public void parsesSmallTableWithTabsAndDuplicates() throws Exception {
        String src = "# comment\nLength=3\nKeyCode=abc\n[Data]\n&a\t甲\na\t一\na  二\na 一\nab\t三\n";
        DayiTable t = DayiTable.parse(new StringReader(src));
        assertEquals(3, t.maxLength());
        assertEquals("甲", t.root('a'));
        assertEquals(2, t.lookup("a").size());
        assertEquals("二", t.lookup("a").get(1));
        assertFalse(t.isKey('d'));
    }
}
