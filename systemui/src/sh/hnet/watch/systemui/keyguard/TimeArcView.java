package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.text.format.DateFormat;
import android.util.AttributeSet;

import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.keyguard.KeyguardUpdateMonitorCallback;
import com.android.systemui.Dependency;

import java.util.Locale;
import java.util.TimeZone;

/**
 * The time at the top of the PIN pad, as Wear Material 3's TimeText on every screen of the watch: hours and minutes
 * in the user's 12- or 24-hour format without AM/PM (TimeTextDefaults.timeFormat), updated every minute through the
 * keyguard's own time callbacks.
 */
public class TimeArcView extends ArcTextView {

    private final KeyguardUpdateMonitor mUpdateMonitor = Dependency.get(KeyguardUpdateMonitor.class);

    private final KeyguardUpdateMonitorCallback mTimeCallback = new KeyguardUpdateMonitorCallback() {
        @Override
        public void onTimeChanged() {
            update();
        }

        @Override
        public void onTimeZoneChanged(TimeZone timeZone) {
            update();
        }

        // The pad stays put while the screen is off and its minute may be gone by the time it wakes (review)
        @Override
        public void onStartedWakingUp() {
            update();
        }
    };

    public TimeArcView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mUpdateMonitor.registerCallback(mTimeCallback);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        mUpdateMonitor.removeCallback(mTimeCallback);
        super.onDetachedFromWindow();
    }

    /** Called also when the pad is shown: the format may have changed while it was away. */
    void update() {
        String skeleton = DateFormat.is24HourFormat(getContext()) ? "HH:mm" : "h:mm";
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
                .replace("a", "").trim();
        setText(DateFormat.format(pattern, System.currentTimeMillis()));
    }
}
