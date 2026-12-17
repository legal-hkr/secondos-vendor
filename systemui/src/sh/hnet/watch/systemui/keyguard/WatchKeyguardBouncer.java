package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.os.Handler;
import android.view.ViewGroup;

import com.android.internal.widget.LockPatternUtils;
import com.android.keyguard.KeyguardSecurityModel;
import com.android.keyguard.KeyguardSecurityModel.SecurityMode;
import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.keyguard.ViewMediatorCallback;
import com.android.systemui.Dependency;
import com.android.systemui.keyguard.DismissCallbackRegistry;
import com.android.systemui.plugins.FalsingManager;
import com.android.systemui.statusbar.phone.KeyguardBouncer;
import com.android.systemui.statusbar.phone.KeyguardBypassController;
import com.android.systemui.statusbar.policy.KeyguardStateController;

/**
 * The watch's bouncer: while the watch is locked with a credential, the bouncer (the PIN pad) is what the keyguard
 * shows, not the phone's lock screen (the notification shade in its keyguard state, opened by swiping up). A watch
 * has no use for that screen: the launcher's face is the locked watch's screen (it occludes the keyguard), and where
 * nothing occludes it – before the first unlock after a restart, or with an app on top – the PIN pad is the one
 * thing to show.
 *
 * <p>AOSP has this mode already, for a locked SIM card: {@link #needsFullscreenBouncer()} makes
 * StatusBarKeyguardViewManager show the bouncer in place of the keyguard (and hide it while an activity occludes
 * the keyguard), and {@link #isFullscreenBouncer()} keeps it from being dismissed back to the keyguard. Here both
 * also answer for a PIN, a password or a pattern.
 *
 * <p>Except while the user may skip the bouncer (a trust agent keeps the watch unlocked on the wrist): showing it
 * then makes AOSP's KeyguardSecurityContainer dismiss the keyguard at once, which KeyguardViewMediator refuses while
 * the screen is going off, and that would leave a keyguard with neither the bouncer nor the shade on screen. In that
 * case the keyguard is AOSP's, unlocked by a swipe without the PIN.
 */
public class WatchKeyguardBouncer extends KeyguardBouncer {

    private final KeyguardUpdateMonitor mUpdateMonitor;
    private final KeyguardStateController mKeyguardState;

    public WatchKeyguardBouncer(Context context, ViewMediatorCallback callback,
            LockPatternUtils lockPatternUtils, ViewGroup container,
            DismissCallbackRegistry dismissCallbackRegistry, FalsingManager falsingManager,
            BouncerExpansionCallback expansionCallback,
            KeyguardStateController keyguardStateController,
            KeyguardUpdateMonitor keyguardUpdateMonitor,
            KeyguardBypassController keyguardBypassController, Handler handler) {
        super(context, callback, lockPatternUtils, container, dismissCallbackRegistry, falsingManager,
                expansionCallback, keyguardStateController, keyguardUpdateMonitor,
                keyguardBypassController, handler);
        mUpdateMonitor = keyguardUpdateMonitor;
        mKeyguardState = keyguardStateController;
    }

    @Override
    public boolean needsFullscreenBouncer() {
        int userId = KeyguardUpdateMonitor.getCurrentUser();
        return isSecure(Dependency.get(KeyguardSecurityModel.class).getSecurityMode(userId))
                && !mUpdateMonitor.getUserCanSkipBouncer(userId);
    }

    @Override
    public boolean isFullscreenBouncer() {
        // Only while the keyguard shows: the view keeps its mode after the bouncer is removed, and the status bar
        // would keep scrimming an unlocked watch for it (review)
        return mKeyguardState.isShowing() && mKeyguardView != null && isSecure(mKeyguardView.getCurrentSecurityMode())
                && !mUpdateMonitor.getUserCanSkipBouncer(KeyguardUpdateMonitor.getCurrentUser());
    }

    /** A credential (PIN, password or pattern) or a locked SIM card, not the swipe-only keyguard. */
    private static boolean isSecure(SecurityMode mode) {
        return mode != SecurityMode.None && mode != SecurityMode.Invalid;
    }
}
