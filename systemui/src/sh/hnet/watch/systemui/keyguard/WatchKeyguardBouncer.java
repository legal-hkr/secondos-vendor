package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.os.Handler;
import android.view.ViewGroup;

import com.android.internal.widget.LockPatternUtils;
import com.android.keyguard.KeyguardSecurityModel;
import com.android.keyguard.KeyguardSecurityModel.SecurityMode;
import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.keyguard.KeyguardUpdateMonitorCallback;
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
 * <p>Also while the user may skip the bouncer. A watch trusted on the wrist has no keyguard (SecondOS's Settings set
 * AOSP's keyguard so); when one comes up regardless, it is to lock the watch (the trust's four hours are over, the
 * watch was taken off, something else locked it), and the word that trust has ended may still be on its way here.
 * AOSP's bouncer would dismiss such a keyguard as it shows – KeyguardSecurityContainer finishes on trust alone – and
 * the unlock that follows clears the very requirement that locked the watch. So {@link #show(boolean, boolean)} waits
 * instead: it requires the credential, as {@link WatchLockPolicy} does, and shows once trust is gone. The phone's
 * lock screen, unlocked by a swipe, is never the watch's.
 */
public class WatchKeyguardBouncer extends KeyguardBouncer {

    private final KeyguardStateController mKeyguardState;
    private final KeyguardUpdateMonitor mUpdateMonitor;

    // A show that waits for trust to end
    private boolean mShowPending;
    private boolean mPendingReset;
    private boolean mPendingScrimmed;

    // Held here: KeyguardUpdateMonitor keeps its callbacks weakly
    private final KeyguardUpdateMonitorCallback mTrustCallback = new KeyguardUpdateMonitorCallback() {
        @Override
        public void onTrustChanged(int userId) {
            if (mShowPending && !mUpdateMonitor.getUserCanSkipBouncer(KeyguardUpdateMonitor.getCurrentUser())) {
                show(mPendingReset, mPendingScrimmed);
            }
        }
    };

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
        mKeyguardState = keyguardStateController;
        mUpdateMonitor = keyguardUpdateMonitor;
        mUpdateMonitor.registerCallback(mTrustCallback);
    }

    @Override
    public void show(boolean resetSecuritySelection, boolean isScrimmed) {
        int userId = KeyguardUpdateMonitor.getCurrentUser();
        if (mKeyguardState.isShowing() && mUpdateMonitor.getUserCanSkipBouncer(userId)
                && isSecure(Dependency.get(KeyguardSecurityModel.class).getSecurityMode(userId))) {
            if (!mShowPending) {
                // Ends trust; TrustManagerService reports every such change, so the wait ends
                mLockPatternUtils.requireCredentialEntry(userId);
            }
            mShowPending = true;
            mPendingReset = resetSecuritySelection;
            mPendingScrimmed = isScrimmed;
            return;
        }
        mShowPending = false;
        super.show(resetSecuritySelection, isScrimmed);
    }

    @Override
    public void hide(boolean destroyView) {
        mShowPending = false;
        super.hide(destroyView);
    }

    @Override
    public boolean needsFullscreenBouncer() {
        int userId = KeyguardUpdateMonitor.getCurrentUser();
        return isSecure(Dependency.get(KeyguardSecurityModel.class).getSecurityMode(userId));
    }

    @Override
    public boolean isFullscreenBouncer() {
        // Only while the keyguard shows: the view keeps its mode after the bouncer is removed, and the status bar
        // would keep scrimming an unlocked watch for it (review)
        return mKeyguardState.isShowing() && mKeyguardView != null && isSecure(mKeyguardView.getCurrentSecurityMode());
    }

    /** A credential (PIN, password or pattern) or a locked SIM card, not the swipe-only keyguard. */
    private static boolean isSecure(SecurityMode mode) {
        return mode != SecurityMode.None && mode != SecurityMode.Invalid;
    }
}
