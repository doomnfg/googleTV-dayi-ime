package tv.dayi.ime;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

/**
 * Home-screen tile: opens the system keyboard picker, then closes itself. This is the way back to
 * Dayi from keyboards that have no switch key of their own (the TCL one). If Dayi is not enabled yet,
 * it opens the keyboard settings instead, since the picker lists enabled keyboards only.
 */
public class PickerActivity extends Activity {

    private boolean pickerRequested;
    private boolean lostFocus;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!isDayiEnabled()) {
            startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            finish();
        }
    }

    private boolean isDayiEnabled() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
            if (info.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            lostFocus = pickerRequested;
        } else if (!pickerRequested) {
            pickerRequested = true;
            // The system only accepts this from the focused window, which it learns of a moment later.
            getWindow().getDecorView().postDelayed(
                    () -> getSystemService(InputMethodManager.class).showInputMethodPicker(), 300);
        } else if (lostFocus) {
            finish(); // the picker closed
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        finish();
    }
}
