package tv.dayi.ime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom-drawn keyboard for D-pad remotes. IME windows don't take view focus on TV, so the
 * service forwards D-pad keys here and this view keeps its own cursor.
 * In compact mode it only draws the candidate bar (used as the candidates view for hard keyboards).
 */
public final class DayiKeyboardView extends View {

    static final String[] KEY_ROWS = {"1234567890", "qwertyuiop", "asdfghjkl;", "zxcvbnm,./"};

    static final int T_KEY = 0, T_CAND = 1, T_PREV = 2, T_NEXT = 3, T_ROOTS = 4,
            T_DEL = 10, T_SYM = 11, T_SPACE = 12, T_MODE = 13, T_CLEAR = 14, T_ENTER = 15, T_SWITCH = 16;

    private static final String SEL_KEYS = "'[]-\\\"()_|";

    private static final int C_BG = 0xFF17181A, C_KEY = 0xFF34373B, C_FN = 0xFF26292D,
            C_FOCUS = 0xFFFFC107, C_TEXT = 0xFFF1F3F4, C_TEXT_DIM = 0xFF9AA0A6,
            C_TEXT_FOCUS = 0xFF111111, C_ROOTS = 0xFF8AB4F8, C_HL = 0xFF3C5A8A;

    static final class Item {
        final int type;
        final RectF r = new RectF();
        String label;
        String sub;
        char ch;
        int index;

        Item(int type) {
            this.type = type;
        }
    }

    private final DayiImeService ime;
    private final boolean compact;
    private final List<List<Item>> rows = new ArrayList<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int curRow = 2, curCol = 0; // starts on 'q'... set to 'a' below
    private int lastKeyRow = 3, lastKeyCol = 0;
    private float unit;

    public DayiKeyboardView(Context ctx, DayiImeService ime, boolean compact) {
        super(ctx);
        this.ime = ime;
        this.compact = compact;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT);
        curRow = 3; // row index: 0 = candidates, 1..4 = key rows, 5 = function row
        curCol = 0; // 'a'
        setFocusable(false);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int ref = Math.min(screenH, screenW);
        int h = compact ? (int) (ref * 0.10f) : (int) (ref * 0.44f);
        setMeasuredDimension(w, h);
    }

    /** Call after any state change. */
    public void refresh() {
        layoutItems();
        clampCursor();
        invalidate();
    }

    // ---------------------------------------------------------------- layout

    private void layoutItems() {
        rows.clear();
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float pad = w * 0.012f;
        float gap = Math.max(4f, w * 0.004f);
        float keyW = (w - 2 * pad - 9 * gap) / 10f;

        float candH;
        float y = pad * 0.6f;
        if (compact) {
            candH = h - 2 * y;
            unit = candH / 1.1f;
        } else {
            // 1.15 units candidate row + 5 rows of 1 unit + gaps
            unit = (h - 2 * y - 5 * gap - gap) / 6.15f;
            candH = unit * 1.15f;
        }

        // candidate row
        List<Item> cand = new ArrayList<>();
        DayiComposer c = ime.composer();
        float x = pad;
        Item roots = new Item(T_ROOTS);
        roots.label = c.isComposing() ? c.roots() : (ime.isChinese() ? "大易 中" : "大易 英");
        roots.sub = c.code();
        roots.r.set(x, y, x + keyW * 1.9f, y + candH);
        x += keyW * 1.9f + gap;
        List<String> page = c.pageCandidates();
        float arrowW = keyW * 0.55f;
        float cellW = keyW * 0.68f;
        if (!page.isEmpty()) {
            boolean multi = c.pageCount() > 1;
            if (multi && c.page() > 0) {
                Item p = new Item(T_PREV);
                p.label = "◀";
                p.r.set(x, y, x + arrowW, y + candH);
                cand.add(p);
                x += arrowW + gap;
            }
            for (int i = 0; i < page.size(); i++) {
                Item it = new Item(T_CAND);
                it.label = page.get(i);
                it.index = i;
                it.sub = compact ? String.valueOf(SEL_KEYS.charAt(i)) : null;
                it.r.set(x, y, x + cellW, y + candH);
                cand.add(it);
                x += cellW + gap;
            }
            if (multi && c.page() + 1 < c.pageCount()) {
                Item n = new Item(T_NEXT);
                n.label = "▶";
                n.sub = (c.page() + 1) + "/" + c.pageCount();
                n.r.set(x, y, x + arrowW * 1.4f, y + candH);
                cand.add(n);
            }
        }
        // roots box is drawn but not part of navigation; keep it separately at index -1
        rootsItem = roots;
        rows.add(cand);
        if (compact) return;

        y += candH + gap * 2;
        boolean zh = ime.isChinese();
        DayiTable t = c.table();
        for (String keys : KEY_ROWS) {
            List<Item> row = new ArrayList<>();
            x = pad;
            for (int i = 0; i < keys.length(); i++) {
                char k = keys.charAt(i);
                Item it = new Item(T_KEY);
                it.ch = k;
                String root = t.root(k);
                it.label = zh && root != null ? root : String.valueOf(k);
                it.sub = zh ? String.valueOf(k) : (root != null ? root : "");
                it.r.set(x, y, x + keyW, y + unit);
                row.add(it);
                x += keyW + gap;
            }
            rows.add(row);
            y += unit + gap;
        }

        List<Item> fn = new ArrayList<>();
        float[] widths = {1.5f, 1f, 2f, 1.5f, 1f, 1f, 2f};
        int[] types = {T_DEL, T_SYM, T_SPACE, T_MODE, T_SWITCH, T_CLEAR, T_ENTER};
        String[] labels = {"⌫ 刪除", "符號", "空白", zh ? "中 / 英" : "英 / 中", "換鍵盤", "清除", ime.enterLabel()};
        x = pad;
        for (int i = 0; i < types.length; i++) {
            Item it = new Item(types[i]);
            it.label = labels[i];
            if (types[i] == T_SYM) {
                it.ch = '=';
                it.sub = "=";
            }
            float ww = keyW * widths[i] + gap * (widths[i] - 1);
            it.r.set(x, y, x + ww, y + unit);
            fn.add(it);
            x += ww + gap;
        }
        rows.add(fn);
    }

    private Item rootsItem;

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        refresh();
    }

    private void clampCursor() {
        if (compact || rows.isEmpty()) return;
        if (curRow == 0 && rows.get(0).isEmpty()) {
            curRow = lastKeyRow;
            curCol = lastKeyCol;
        }
        curRow = Math.max(0, Math.min(rows.size() - 1, curRow));
        int n = rows.get(curRow).size();
        curCol = n == 0 ? 0 : Math.max(0, Math.min(n - 1, curCol));
    }

    // ---------------------------------------------------------------- navigation

    /** Handles a D-pad key while the keyboard is shown. Returns true if consumed. */
    public boolean handleDpad(int keyCode) {
        if (rows.isEmpty()) layoutItems();
        if (rows.isEmpty()) return false;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                moveH(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                moveH(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                moveV(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                moveV(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                activate();
                return true;
            default:
                return false;
        }
    }

    private void moveH(int d) {
        int n = rows.get(curRow).size();
        if (n == 0) return;
        curCol = (curCol + d + n) % n;
        invalidate();
    }

    private void moveV(int d) {
        float cx = rows.get(curRow).isEmpty() ? 0 : rows.get(curRow).get(curCol).r.centerX();
        int r = curRow;
        do {
            r += d;
        } while (r >= 0 && r < rows.size() && rows.get(r).isEmpty());
        if (r < 0 || r >= rows.size()) return;
        curRow = r;
        List<Item> row = rows.get(r);
        int best = 0;
        float bd = Float.MAX_VALUE;
        for (int i = 0; i < row.size(); i++) {
            float dd = Math.abs(row.get(i).r.centerX() - cx);
            if (dd < bd) {
                bd = dd;
                best = i;
            }
        }
        curCol = best;
        invalidate();
    }

    private void activate() {
        List<Item> row = rows.get(curRow);
        if (row.isEmpty()) return;
        Item it = row.get(curCol);
        if (curRow >= 1 && curRow <= 4) {
            lastKeyRow = curRow;
            lastKeyCol = curCol;
        }
        switch (it.type) {
            case T_KEY:
            case T_SYM:
                ime.onSoftKey(it.ch);
                // Nothing left to type for this code: go straight to the first candidate.
                if (ime.composer().isComplete()) {
                    curRow = 0;
                    curCol = 0;
                }
                break;
            case T_CAND:
                ime.onSoftCandidate(it.index);
                curRow = lastKeyRow;
                curCol = lastKeyCol;
                break;
            case T_PREV:
                ime.onSoftPage(-1);
                break;
            case T_NEXT:
                ime.onSoftPage(1);
                break;
            case T_DEL:
                ime.onSoftDelete();
                break;
            case T_SPACE:
                ime.onSoftSpace();
                break;
            case T_MODE:
                ime.toggleMode();
                break;
            case T_SWITCH:
                ime.switchKeyboard();
                break;
            case T_CLEAR:
                ime.onSoftClear();
                break;
            case T_ENTER:
                ime.onSoftEnter();
                break;
            default:
                break;
        }
        refresh();
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (rows.isEmpty()) layoutItems();
        canvas.drawColor(C_BG);
        if (rows.isEmpty()) return;
        DayiComposer c = ime.composer();

        // roots / mode box
        if (rootsItem != null) {
            Item r = rootsItem;
            boolean composing = c.isComposing();
            fill.setColor(C_FN);
            canvas.drawRoundRect(r.r, unit * 0.12f, unit * 0.12f, fill);
            float size = unit * (composing ? 0.62f : 0.42f);
            text.setTextSize(size);
            fitText(r.label, r.r.width() * 0.92f, size);
            text.setColor(composing ? C_ROOTS : C_TEXT_DIM);
            float cy = r.r.centerY() + (composing ? -unit * 0.05f : 0);
            drawCentered(canvas, r.label, r.r.centerX(), cy);
            if (composing) {
                text.setTextSize(unit * 0.26f);
                text.setColor(C_TEXT_DIM);
                drawCentered(canvas, r.sub, r.r.centerX(), r.r.bottom - unit * 0.2f);
            }
        }

        for (int ri = 0; ri < rows.size(); ri++) {
            List<Item> row = rows.get(ri);
            for (int ci = 0; ci < row.size(); ci++) {
                Item it = row.get(ci);
                boolean focus = !compact && ri == curRow && ci == curCol;
                boolean hl = compact && it.type == T_CAND && it.index == c.highlight();
                drawItem(canvas, it, focus, hl);
            }
        }
    }

    private void drawItem(Canvas canvas, Item it, boolean focus, boolean hl) {
        int bg;
        if (focus) bg = C_FOCUS;
        else if (hl) bg = C_HL;
        else if (it.type == T_KEY) bg = C_KEY;
        else if (it.type == T_CAND) bg = 0x00000000;
        else bg = C_FN;
        float rad = unit * 0.12f;
        if (bg != 0) {
            fill.setColor(bg);
            RectF r = it.r;
            if (focus) {
                float g = unit * 0.04f;
                canvas.drawRoundRect(r.left - g, r.top - g, r.right + g, r.bottom + g, rad, rad, fill);
            } else {
                canvas.drawRoundRect(r, rad, rad, fill);
            }
        }
        int fg = focus ? C_TEXT_FOCUS : C_TEXT;
        int fgDim = focus ? 0xFF333333 : C_TEXT_DIM;
        float cx = it.r.centerX();
        switch (it.type) {
            case T_KEY: {
                boolean cjk = it.label.length() > 0 && it.label.charAt(0) > 0x2E80;
                text.setTextSize(unit * (cjk ? 0.56f : 0.5f));
                text.setColor(fg);
                drawCentered(canvas, it.label, cx - it.r.width() * 0.08f, it.r.centerY() + unit * 0.04f);
                if (it.sub != null && !it.sub.isEmpty()) {
                    text.setTextSize(unit * 0.28f);
                    text.setColor(fgDim);
                    text.setTextAlign(Paint.Align.RIGHT);
                    canvas.drawText(it.sub, it.r.right - unit * 0.1f, it.r.bottom - unit * 0.12f, text);
                    text.setTextAlign(Paint.Align.CENTER);
                }
                break;
            }
            case T_CAND: {
                text.setTextSize(unit * 0.62f);
                fitText(it.label, it.r.width() * 0.95f, unit * 0.62f);
                text.setColor(fg);
                drawCentered(canvas, it.label, cx, it.r.centerY() + (it.sub != null ? unit * 0.04f : 0));
                if (it.sub != null) {
                    text.setTextSize(unit * 0.22f);
                    text.setColor(fgDim);
                    canvas.drawText(it.sub, it.r.left + unit * 0.12f, it.r.top + unit * 0.24f, text);
                }
                break;
            }
            case T_NEXT:
            case T_PREV:
                text.setTextSize(unit * 0.4f);
                text.setColor(fg);
                drawCentered(canvas, it.label, cx, it.r.centerY() - (it.sub != null ? unit * 0.08f : 0));
                if (it.sub != null) {
                    text.setTextSize(unit * 0.22f);
                    text.setColor(fgDim);
                    drawCentered(canvas, it.sub, cx, it.r.bottom - unit * 0.18f);
                }
                break;
            default: {
                text.setTextSize(unit * 0.38f);
                fitText(it.label, it.r.width() * 0.9f, unit * 0.38f);
                text.setColor(fg);
                drawCentered(canvas, it.label, cx, it.r.centerY());
                break;
            }
        }
    }

    private void fitText(String s, float maxW, float size) {
        text.setTextSize(size);
        float w = text.measureText(s);
        if (w > maxW && w > 0) text.setTextSize(size * maxW / w);
    }

    private void drawCentered(Canvas canvas, String s, float cx, float cy) {
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, text);
    }
}
