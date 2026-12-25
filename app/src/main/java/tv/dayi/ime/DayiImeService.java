package tv.dayi.ime;

import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 大易輸入法 for Android TV. On-screen keyboard driven by the D-pad, plus standard Dayi typing
 * from a hardware keyboard (candidate bar only). Composing state stays inside the IME; only
 * the chosen character is committed to the app.
 */
public class DayiImeService extends InputMethodService {

    private static final String TAG = "DayiIme";
    private static final String SEL_KEYS = "'[]-\\";
    private static final String SEL_KEYS_SHIFT = "\"()_|";

    private static DayiTable sTable;

    private DayiComposer composer;
    private DayiKeyboardView inputView;
    private DayiKeyboardView candView;
    private boolean chinese = true;
    private boolean shiftAlone;
    private String enterLabel = "確定";
    /** Key codes whose DOWN we consumed, so their UP is consumed too. */
    private final Set<Integer> consumed = new HashSet<>();

    @Override
    public void onCreate() {
        super.onCreate();
        composer = new DayiComposer(table());
    }

    private DayiTable table() {
        if (sTable == null) {
            long t0 = System.currentTimeMillis();
            try (InputStream in = getAssets().open("dayi3.txt")) {
                sTable = DayiTable.load(in);
            } catch (IOException e) {
                Log.e(TAG, "cannot load table", e);
                try {
                    sTable = DayiTable.parse(new java.io.StringReader("[Data]\n"));
                } catch (IOException ignored) {
                    // unreachable
                }
            }
            Log.i(TAG, "table loaded: " + sTable.codeCount() + " codes, " + sTable.rootCount()
                    + " roots in " + (System.currentTimeMillis() - t0) + " ms");
        }
        return sTable;
    }

    // ------------------------------------------------------------ accessors for the view

    DayiComposer composer() {
        return composer;
    }

    boolean isChinese() {
        return chinese;
    }

    String enterLabel() {
        return enterLabel;
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false; // never use extract mode on TV
    }

    @Override
    public View onCreateInputView() {
        inputView = new DayiKeyboardView(this, this, false);
        return inputView;
    }

    @Override
    public View onCreateCandidatesView() {
        candView = new DayiKeyboardView(this, this, true);
        return candView;
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        composer.clear();
        consumed.clear();
        enterLabel = labelFor(attribute);
        updateUi();
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        enterLabel = labelFor(info);
        updateUi();
    }

    @Override
    public void onFinishInput() {
        composer.clear();
        consumed.clear();
        super.onFinishInput();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        composer.clear();
        super.onFinishInputView(finishingInput);
    }

    private static String labelFor(EditorInfo ei) {
        if (ei == null) return "確定";
        if ((ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return "確定";
        switch (ei.imeOptions & EditorInfo.IME_MASK_ACTION) {
            case EditorInfo.IME_ACTION_SEARCH: return "搜尋";
            case EditorInfo.IME_ACTION_GO: return "前往";
            case EditorInfo.IME_ACTION_SEND: return "送出";
            case EditorInfo.IME_ACTION_NEXT: return "下一個";
            case EditorInfo.IME_ACTION_DONE: return "完成";
            default: return "確定";
        }
    }

    private void updateUi() {
        boolean showCand = composer.isComposing() && !isInputViewShown();
        setCandidatesViewShown(showCand);
        if (inputView != null) inputView.refresh();
        if (candView != null) candView.refresh();
    }

    // ------------------------------------------------------------ output

    private void commit(String s) {
        if (s == null || s.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
    }

    private void performEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        int action = ei == null ? EditorInfo.IME_ACTION_UNSPECIFIED : ei.imeOptions & EditorInfo.IME_MASK_ACTION;
        boolean noAction = ei == null || (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action);
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        }
    }

    // ------------------------------------------------------------ soft keyboard callbacks

    void onSoftKey(char c) {
        if (chinese) {
            composer.append(c);
        } else {
            commit(String.valueOf(c));
        }
        updateUi();
    }

    void onSoftCandidate(int index) {
        commit(composer.pick(index));
        updateUi();
    }

    void onSoftPage(int d) {
        if (d > 0) composer.nextPage();
        else composer.prevPage();
        updateUi();
    }

    void onSoftDelete() {
        if (!composer.backspace()) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        updateUi();
    }

    void onSoftSpace() {
        if (composer.isComposing()) {
            commit(composer.pickHighlighted());
        } else {
            commit(" ");
        }
        updateUi();
    }

    void onSoftClear() {
        composer.clear();
        updateUi();
    }

    void onSoftEnter() {
        if (composer.isComposing()) commit(composer.pickHighlighted());
        performEnter();
        updateUi();
    }

    /** Switches to the other enabled keyboard; with several to choose from, shows the system picker. */
    void switchKeyboard() {
        composer.clear();
        updateUi();
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        List<String> others = new ArrayList<>();
        for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
            if (!info.getPackageName().equals(getPackageName())) others.add(info.getId());
        }
        if (others.size() == 1) switchInputMethod(others.get(0));
        else imm.showInputMethodPicker();
    }

    void toggleMode() {
        chinese = !chinese;
        composer.clear();
        updateUi();
    }

    // ------------------------------------------------------------ key handling

    private static boolean isDpad(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER;
    }

    /** True if the event comes from a full (alphabetic) keyboard, real or virtual. */
    private static boolean fromFullKeyboard(KeyEvent event) {
        InputDevice dev = event.getDevice();
        if (dev == null) return true;
        return dev.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && event.getKeyCharacterMap().getKeyboardType() == KeyCharacterMap.FULL;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean handled = handleKeyDown(keyCode, event);
        if (handled) consumed.add(keyCode);
        else consumed.remove(keyCode);
        return handled || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            if (shiftAlone) {
                shiftAlone = false;
                toggleMode();
            }
        }
        if (consumed.remove(keyCode)) return true;
        return super.onKeyUp(keyCode, event);
    }

    private boolean handleKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            shiftAlone = event.getRepeatCount() == 0 && (event.getMetaState() & ~KeyEvent.META_SHIFT_MASK) == 0;
            return false;
        }
        shiftAlone = false;

        boolean viewShown = isInputViewShown() && inputView != null;

        // BACK: drop composing first, otherwise let the system hide the keyboard.
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (composer.isComposing()) {
                composer.clear();
                updateUi();
                return true;
            }
            return false;
        }

        // Remote D-pad drives the on-screen keyboard.
        if (viewShown && (isDpad(keyCode)
                || ((keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                        && !fromFullKeyboard(event)))) {
            return inputView.handleDpad(keyCode);
        }

        // ---- hardware keyboard path ----
        if (keyCode == KeyEvent.KEYCODE_SPACE && event.isCtrlPressed()) {
            toggleMode();
            return true;
        }
        if (event.isCtrlPressed() || event.isAltPressed() || event.isMetaPressed()) return false;
        if (!chinese) return false;

        boolean composing = composer.isComposing();
        switch (keyCode) {
            case KeyEvent.KEYCODE_DEL:
                if (composing) {
                    composer.backspace();
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_ESCAPE:
                if (composing) {
                    composer.clear();
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_SPACE:
                if (composing) {
                    commit(composer.pickHighlighted());
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (composing) {
                    commit(composer.pickHighlighted());
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (composing) {
                    composer.moveHighlight(keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
                if (composing) {
                    composer.prevPage();
                    updateUi();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                if (composing) {
                    composer.nextPage();
                    updateUi();
                    return true;
                }
                return false;
            default:
                break;
        }

        int uc = event.getUnicodeChar(event.getMetaState());
        if (uc == 0 || (uc & KeyCharacterMap.COMBINING_ACCENT) != 0) return false;
        char ch = (char) uc;

        if (composing) {
            int sel = SEL_KEYS.indexOf(ch);
            if (sel < 0) {
                int s2 = SEL_KEYS_SHIFT.indexOf(ch);
                if (s2 >= 0) sel = 5 + s2;
            }
            if (sel >= 0) {
                String s = composer.pick(sel);
                if (s != null) commit(s);
                updateUi();
                return true;
            }
            // '=' while composing pages forward (no Dayi code continues with '=').
            if (ch == '=') {
                composer.nextPage();
                updateUi();
                return true;
            }
        }
        if (composer.append(ch)) {
            updateUi();
            return true;
        }
        return false;
    }
}
