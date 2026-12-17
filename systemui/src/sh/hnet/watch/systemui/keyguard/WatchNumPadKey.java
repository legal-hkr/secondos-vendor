package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

import com.android.keyguard.NumPadKey;
import com.android.systemui.R;

/**
 * A digit key of the PIN pad: AOSP's NumPadKey (it types into the PIN, wakes the screen and clicks), drawn as the
 * keyboard's number pad key – the digit alone, centred, on the key's own background (secondos_num_pad_key) – rather
 * than a phone's digit over its letters.
 */
public class WatchNumPadKey extends NumPadKey {

    public WatchNumPadKey(Context context, AttributeSet attrs) {
        super(context, attrs, 0, R.layout.secondos_num_pad_key);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        View digit = findViewById(R.id.digit_text);
        int left = (getWidth() - digit.getMeasuredWidth()) / 2;
        int top = (getHeight() - digit.getMeasuredHeight()) / 2;
        digit.layout(left, top, left + digit.getMeasuredWidth(), top + digit.getMeasuredHeight());
        // NumPadKey shows the letters' view (empty) for 0 and 1; it has no place here
        findViewById(R.id.klondike_text).layout(0, 0, 0, 0);
    }
}
