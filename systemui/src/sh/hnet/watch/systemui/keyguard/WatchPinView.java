package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.os.CountDownTimer;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.android.internal.widget.ILockSettings;
import com.android.internal.widget.LockPatternUtils;
import com.android.keyguard.KeyguardPINView;
import com.android.keyguard.KeyguardSecurityCallback;
import com.android.keyguard.KeyguardSecurityModel.SecurityMode;
import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.systemui.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The watch's PIN pad (Settings SPEC §3.11, board S22): AOSP's KeyguardPINView – the same checking, reporting,
 * lockout and unlocking (KeyguardAbsKeyInputView) – with the watch's layout and these differences:
 * <ul>
 * <li>The PIN is checked as soon as it has as many digits as the PIN that Settings stored (D33 A: every length from
 * 4 to 6), through AOSP's own {@link #verifyPasswordAndUnlock()}. Settings keeps the length in LockSettingsService's
 * store under {@link #PIN_LENGTH_KEY} (readable before the first unlock, by platform apps only); a PIN of any
 * other or unknown length (set another way) gets AOSP's confirm key instead.</li>
 * <li>A wrong PIN is a pop-up ({@link FailurePopupView}); too many are counted down on the bottom arc, the keys and
 * Delete disabled meanwhile – both instead of AOSP's message line, which stays hidden here.</li>
 * <li>No timeout dialog: see {@link WatchCallback}.</li>
 * <li>A swipe to the right goes back, as the watch's Back, the way AOSP's cancel button would (CarSystemUI's).</li>
 * </ul>
 * The time between Gatekeeper's attempts is Android's; nothing here changes when or how long the pad waits.
 */
public class WatchPinView extends KeyguardPINView {

    private static final String TAG = "WatchPinView";

    /**
     * The PIN's length, as SecondOS Settings writes it to LockSettingsService (ILockSettings.setLong) when it sets
     * a PIN and clears it when it removes one; 0 or missing: unknown.
     */
    public static final String PIN_LENGTH_KEY = "sh.hnet.lockscreen.pin_length";
    /**
     * The credential the length belongs to: LockSettingsService's synthetic password handle when Settings set the
     * PIN. Any change of the credential gives a new handle, so a PIN set another way (adb shell locksettings) leaves
     * them different and the length is not trusted – it would check at the wrong digit every time.
     */
    public static final String PIN_HANDLE_KEY = "sh.hnet.lockscreen.pin_sp_handle";
    /** The lengths checked without a confirm key (Settings: a PIN of 4 to 6 digits). */
    private static final int MIN_AUTO_LENGTH = 4;
    private static final int MAX_AUTO_LENGTH = 6;

    // The pad appears with Wear M3's defaultEffectsSpec and goes with its fastEffectsSpec (standard scheme)
    private static final float DEFAULT_EFFECTS_STIFFNESS = 500f;
    private static final float FAST_EFFECTS_STIFFNESS = 1400f;
    private static final float DEFAULT_SPATIAL_STIFFNESS = 500f;

    private final List<View> mKeys = new ArrayList<>();
    private ShapeEntryView mEntry;
    private View mPad;
    private View mDelete;
    private View mEnter;
    private TimeArcView mTime;
    private ArcTextView mLockout;
    private FailurePopupView mFailure;
    private CountDownTimer mLockoutTimer;
    private SwipeRightDetector mSwipe;
    private SpringAnimation mAppear;
    private SpringAnimation mFade;
    private boolean mSwiping;
    private int mPinLength;

    /**
     * Wrong PINs in a row checked at the stored length. A length that doesn't fit the PIN (a fault elsewhere) would
     * fail every automatic check – each one a real attempt for Gatekeeper's waits – and, if too long, never let the
     * PIN be sent: after {@link #MAX_AUTO_FAILURES} the confirm key comes back until the next unlock (review).
     */
    private int mAutoFailures;
    private static final int MAX_AUTO_FAILURES = 3;

    public WatchPinView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mPad = findViewById(R.id.container);
        mEntry = (ShapeEntryView) mPasswordEntry;
        mEntry.setDigitListener(this::onDigitAppended);
        int[] keys = {R.id.key0, R.id.key1, R.id.key2, R.id.key3, R.id.key4, R.id.key5, R.id.key6,
                R.id.key7, R.id.key8, R.id.key9};
        for (int id : keys) {
            mKeys.add(findViewById(id));
        }
        mDelete = findViewById(R.id.delete_button);
        mEnter = findViewById(R.id.key_enter);
        mTime = findViewById(R.id.secondos_time);
        mLockout = findViewById(R.id.secondos_lockout);
        mFailure = findViewById(R.id.secondos_failure);
        mSwipe = new SwipeRightDetector(this);
        mAppear = spring(mPad, DynamicAnimation.ALPHA, 1f, DEFAULT_EFFECTS_STIFFNESS);
    }

    // The PIN's length and checking it

    /**
     * Reads the stored length; outside 4–6, stored for another credential than the current one, or unreadable, it is
     * unknown and the confirm key shows.
     */
    private void updatePinLength() {
        int userId = KeyguardUpdateMonitor.getCurrentUser();
        long length = 0;
        try {
            ILockSettings settings = mLockPatternUtils.getLockSettings();
            long handle = settings.getLong(PIN_HANDLE_KEY, 0, userId);
            long current = settings.getLong(LockPatternUtils.SYNTHETIC_PASSWORD_HANDLE_KEY, 0, userId);
            if (handle != 0 && handle == current) {
                length = settings.getLong(PIN_LENGTH_KEY, 0, userId);
            }
        } catch (RemoteException e) {
            Log.w(TAG, "Can't read the PIN's length; the PIN is confirmed by its key", e);
        }
        boolean usable = length >= MIN_AUTO_LENGTH && length <= MAX_AUTO_LENGTH && mAutoFailures < MAX_AUTO_FAILURES;
        mPinLength = usable ? (int) length : 0;
        mEnter.setVisibility(mPinLength > 0 ? View.GONE : View.VISIBLE);
    }

    private void onDigitAppended() {
        if (mPinLength > 0 && mPasswordEntry.getText().length() == mPinLength) {
            verifyPasswordAndUnlock();
        }
    }

    @Override
    protected void verifyPasswordAndUnlock() {
        // AOSP doesn't count (nor report) an entry of up to MINIMUM_PASSWORD_LENGTH_BEFORE_REPORT digits and only
        // writes "Wrong PIN" in its message line: shown here as the pop-up, as for any wrong PIN. Only with the
        // confirm key can it happen.
        int length = mPasswordEntry.getText().length();
        boolean tooShort = length > 0 && length <= MINIMUM_PASSWORD_LENGTH_BEFORE_REPORT
                && mPasswordEntry.isEnabled();
        super.verifyPasswordAndUnlock();
        if (tooShort) {
            showWrongPin();
        }
    }

    private void showWrongPin() {
        mFailure.show(getContext().getString(R.string.secondos_kg_error_wrong_pin));
    }

    /**
     * The callback to AOSP's KeyguardSecurityContainer, through which every attempt is reported. A failure with a
     * lockout makes the container also show a phone's AlertDialog ("You have incorrectly typed your PIN …",
     * KeyguardSecurityContainer.showTimeoutDialog); the watch shows the wait on the bottom arc instead. So the
     * failure is reported here without its timeout – the container still records the failed attempt (the
     * device-admin wipe policy and its warnings included) – and the one other effect of a timeout there, telling
     * trust agents about the lockout (LockPatternUtils.reportPasswordLockout), is done here as the container does it.
     * The lockout itself is Gatekeeper's and the countdown is KeyguardAbsKeyInputView's handleAttemptLockout, which
     * both stay as AOSP has them.
     */
    private final class WatchCallback implements KeyguardSecurityCallback {
        private final KeyguardSecurityCallback mDelegate;

        WatchCallback(KeyguardSecurityCallback delegate) {
            mDelegate = delegate;
        }

        @Override
        public void reportUnlockAttempt(int userId, boolean success, int timeoutMs) {
            if (success) {
                mAutoFailures = 0;
            } else if (mPinLength > 0 && ++mAutoFailures >= MAX_AUTO_FAILURES) {
                updatePinLength();
            }
            if (success || timeoutMs <= 0) {
                mDelegate.reportUnlockAttempt(userId, success, timeoutMs);
            } else {
                mDelegate.reportUnlockAttempt(userId, false, 0);
                mLockPatternUtils.reportPasswordLockout(timeoutMs, userId);
            }
            if (!success) {
                showWrongPin();
            }
        }

        @Override
        public void dismiss(boolean securityVerified, int targetUserId, SecurityMode expectedSecurityMode) {
            mDelegate.dismiss(securityVerified, targetUserId, expectedSecurityMode);
        }

        @Override
        public void dismiss(boolean securityVerified, int targetUserId, boolean bypassSecondaryLockScreen,
                SecurityMode expectedSecurityMode) {
            mDelegate.dismiss(securityVerified, targetUserId, bypassSecondaryLockScreen, expectedSecurityMode);
        }

        @Override
        public void userActivity() {
            mDelegate.userActivity();
        }

        @Override
        public boolean isVerifyUnlockOnly() {
            return mDelegate.isVerifyUnlockOnly();
        }

        @Override
        public void reset() {
            mDelegate.reset();
        }

        @Override
        public void onCancelClicked() {
            mDelegate.onCancelClicked();
        }

        @Override
        public void onUserInput() {
            mDelegate.onUserInput();
        }
    }

    @Override
    public void setKeyguardCallback(KeyguardSecurityCallback callback) {
        super.setKeyguardCallback(callback == null || callback instanceof WatchCallback
                ? callback : new WatchCallback(callback));
    }

    // Lockout: the wait on the bottom arc

    @Override
    protected void handleAttemptLockout(long elapsedRealtimeDeadline) {
        setPasswordEntryEnabled(false);
        cancelLockoutTimer();
        long seconds = (long) Math.ceil((elapsedRealtimeDeadline - SystemClock.elapsedRealtime()) / 1000.0);
        showWait((int) Math.max(0, seconds));
        mLockout.setVisibility(View.VISIBLE);
        // As AOSP's countdown: once a second, the remaining seconds rounded
        mLockoutTimer = new CountDownTimer(seconds * 1000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                showWait((int) Math.round(millisUntilFinished / 1000.0));
            }

            @Override
            public void onFinish() {
                mLockoutTimer = null;
                mLockout.setVisibility(View.GONE);
                resetState();
            }
        }.start();
    }

    /** "Try again in 30 s"; above a minute in whole minutes, rounded up ("Try again in 2 min"). */
    private void showWait(int seconds) {
        String duration = seconds <= 60
                ? getContext().getString(R.string.secondos_kg_duration_seconds, seconds)
                : getContext().getString(R.string.secondos_kg_duration_minutes, (seconds + 59) / 60);
        mLockout.setText(getContext().getString(R.string.secondos_kg_try_again_in, duration));
    }

    private void cancelLockoutTimer() {
        if (mLockoutTimer != null) {
            mLockoutTimer.cancel();
            mLockoutTimer = null;
        }
    }

    @Override
    protected void resetState() {
        cancelLockoutTimer();
        mLockout.setVisibility(View.GONE);
        super.resetState();
    }

    /** Also the keys and Delete, in the components' disabled colors (AOSP disables only the entry and Enter). */
    @Override
    protected void setPasswordEntryEnabled(boolean enabled) {
        super.setPasswordEntryEnabled(enabled);
        for (View key : mKeys) {
            key.setEnabled(enabled);
        }
        mDelete.setEnabled(enabled);
    }

    // The pad's life

    @Override
    public void reset() {
        // An unlock cut short (the screen went off during its fade, review): the pad shows again in full
        if (mFade != null) {
            mFade.cancel();
            mFade = null;
        }
        setAlpha(1f);
        setTranslationX(0f);
        mPad.setAlpha(1f);
        updatePinLength();
        mFailure.hideNow();
        super.reset();
    }

    @Override
    public void onResume(int reason) {
        // Shown again after an unlock's fade or a swipe that went back
        setAlpha(1f);
        setTranslationX(0f);
        updatePinLength();
        mTime.update();
        super.onResume(reason);
    }

    @Override
    public void onPause() {
        mFailure.hideNow();
        super.onPause();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelLockoutTimer();
        super.onDetachedFromWindow();
    }

    /** The pad (not the black behind it, which hides the face at once) fades in. */
    @Override
    public void startAppearAnimation() {
        setAlpha(1f);
        setTranslationX(0f);
        mAppear.cancel();
        mPad.setAlpha(0f);
        mAppear.start();
    }

    /** Unlocked: the pad fades out before the keyguard goes. */
    @Override
    public boolean startDisappearAnimation(Runnable finishRunnable) {
        mAppear.skipToEnd();
        SpringAnimation fade = spring(this, DynamicAnimation.ALPHA, 0f, FAST_EFFECTS_STIFFNESS);
        if (finishRunnable != null) {
            fade.addEndListener((animation, canceled, value, velocity) -> finishRunnable.run());
        }
        mFade = fade;
        fade.start();
        return true;
    }

    private static SpringAnimation spring(View view, DynamicAnimation.ViewProperty property, float target,
            float stiffness) {
        SpringAnimation spring = new SpringAnimation(view, property, target);
        spring.getSpring().setStiffness(stiffness).setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY);
        return spring;
    }

    // Back: a swipe to the right

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (mFailure.isShowing()) {
            // The pop-up's own swipe dismisses only the pop-up
            return false;
        }
        mSwipe.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mSwiping = false;
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !mSwiping && mayGoBack()
                && mSwipe.shouldStart(event)) {
            mSwiping = true;
        }
        return mSwiping;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        mSwipe.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!mSwiping && mayGoBack() && mSwipe.shouldStart(event)) {
                    mSwiping = true;
                }
                if (mSwiping) {
                    setTranslationX(mSwipe.distance(event));
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean back = mSwiping && mSwipe.isSwipe(event);
                endSwipe();
                if (back) {
                    goBack();
                } else {
                    spring(this, DynamicAnimation.TRANSLATION_X, 0f, DEFAULT_SPATIAL_STIFFNESS).start();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                endSwipe();
                setTranslationX(0f);
                return true;
        }
        return super.onTouchEvent(event);
    }

    /**
     * Not while a PIN is being checked: going back cancels the check (onPause), and its result – a wrong attempt that
     * Gatekeeper counts all the same – would never be reported (review).
     */
    private boolean mayGoBack() {
        return mPendingLockCheck == null;
    }

    private void endSwipe() {
        mSwiping = false;
        mSwipe.recycle();
    }

    /**
     * Back to what the bouncer covers, as AOSP's cancel button does (KeyguardPINView, used by CarSystemUI): the
     * keyguard resets, which hides the bouncer over an activity that occludes the keyguard (the launcher's face,
     * whose requestDismissKeyguard is then cancelled) and keeps it where nothing does.
     */
    private void goBack() {
        setTranslationX(0f);
        // Where nothing occludes the keyguard the pad stays: without what was typed
        resetPasswordText(false /* animate */, false /* announce */);
        if (mCallback != null) {
            mCallback.reset();
            mCallback.onCancelClicked();
        }
    }
}
