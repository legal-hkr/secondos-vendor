package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.os.RemoteException;
import android.util.Log;
import android.view.WindowManagerGlobal;

import com.android.internal.widget.LockPatternUtils;
import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.keyguard.KeyguardUpdateMonitorCallback;
import com.android.systemui.Dependency;
import com.android.systemui.SystemUI;
import com.android.systemui.statusbar.policy.KeyguardStateController;

/**
 * The watch's lock rule, kept where the keyguard lives: a keyguard that is up asks for the credential, and a watch
 * that is trusted (worn, and unlocked on the wrist) has no keyguard at all. SecondOS's Settings set AOSP's keyguard
 * not to lock because the screen went off and Android to lock when trust ends; that leaves two cases, closed here so
 * that whatever fails, the watch ends locked:
 *
 * <ul>
 * <li>A watch with a credential is asleep with no keyguard and no trust (unlocked off the wrist, or the trust agent
 * gone): locked now, the way TrustManagerService locks when trust is lost. Checked when the screen has gone off, and
 * when a keyguard on its way out at that moment has gone.
 * <li>The keyguard comes up while the user may still skip the bouncer (something else locked a trusted watch): the
 * credential is required from now, as the user's own lockdown requires it – also behind the face, where no bouncer
 * shows. {@link WatchKeyguardBouncer} keeps the bouncer from dismissing such a keyguard meanwhile.
 * </ul>
 *
 * A SystemUI service, started with the others (config_systemUIVendorServiceComponent, AOSP's place for a device's
 * own).
 */
public class WatchLockPolicy extends SystemUI {

    private static final String TAG = "WatchLockPolicy";

    private KeyguardUpdateMonitor mUpdateMonitor;
    private KeyguardStateController mKeyguardState;
    private LockPatternUtils mLockPatternUtils;
    private boolean mShowing;

    private final KeyguardUpdateMonitorCallback mSleepCallback = new KeyguardUpdateMonitorCallback() {
        @Override
        public void onFinishedGoingToSleep(int why) {
            lockIfAsleepWithoutTrust();
        }
    };

    private final KeyguardStateController.Callback mKeyguardCallback = new KeyguardStateController.Callback() {
        @Override
        public void onKeyguardShowingChanged() {
            // Also called when only the occlusion changes: the keyguard coming up or going is what counts
            boolean showing = mKeyguardState.isShowing();
            if (showing == mShowing) {
                return;
            }
            mShowing = showing;
            if (!showing) {
                // It was still going when the screen went off (it reads as showing until its exit animation)
                if (!mUpdateMonitor.isDeviceInteractive()) {
                    lockIfAsleepWithoutTrust();
                }
                return;
            }
            int userId = KeyguardUpdateMonitor.getCurrentUser();
            if (mLockPatternUtils.isSecure(userId) && mUpdateMonitor.getUserCanSkipBouncer(userId)) {
                Log.i(TAG, "Locked while trusted: the credential is required");
                mLockPatternUtils.requireCredentialEntry(userId);
            }
        }
    };

    private void lockIfAsleepWithoutTrust() {
        int userId = KeyguardUpdateMonitor.getCurrentUser();
        if (mKeyguardState.isShowing() || mUpdateMonitor.getUserHasTrust(userId)
                || !mLockPatternUtils.isSecure(userId)) {
            return;
        }
        Log.i(TAG, "Asleep without trust: locking");
        try {
            WindowManagerGlobal.getWindowManagerService().lockNow(null);
        } catch (RemoteException e) {
            Log.e(TAG, "Not locked", e);
        }
    }

    public WatchLockPolicy(Context context) {
        super(context);
    }

    @Override
    public void start() {
        mUpdateMonitor = Dependency.get(KeyguardUpdateMonitor.class);
        mKeyguardState = Dependency.get(KeyguardStateController.class);
        mLockPatternUtils = new LockPatternUtils(mContext);
        mShowing = mKeyguardState.isShowing();
        mUpdateMonitor.registerCallback(mSleepCallback);
        mKeyguardState.addCallback(mKeyguardCallback);
    }
}
