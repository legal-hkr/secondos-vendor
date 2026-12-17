package sh.hnet.watch.systemui.keyguard;

import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Wear's Back: a swipe to the right (Settings SPEC §2, 7). Follows one touch sequence on a view: {@link #shouldStart}
 * tells when the movement has become a swipe to the right (for onInterceptTouchEvent), {@link #isSwipe} on the
 * finger's lift whether it went far or fast enough to count (a third of the width, or a fling).
 */
final class SwipeRightDetector {

    private final View mView;
    private final int mTouchSlop;
    private final int mMinFlingVelocity;
    private VelocityTracker mVelocityTracker;
    private float mDownX;
    private float mDownY;

    SwipeRightDetector(View view) {
        mView = view;
        ViewConfiguration configuration = ViewConfiguration.get(view.getContext());
        mTouchSlop = configuration.getScaledTouchSlop();
        mMinFlingVelocity = configuration.getScaledMinimumFlingVelocity();
    }

    /** Feed every event of the sequence. */
    void onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mDownX = event.getRawX();
            mDownY = event.getRawY();
            if (mVelocityTracker != null) {
                mVelocityTracker.recycle();
            }
            mVelocityTracker = VelocityTracker.obtain();
        }
        if (mVelocityTracker != null) {
            mVelocityTracker.addMovement(event);
        }
    }

    /** The distance to the right so far. */
    float distance(MotionEvent event) {
        return Math.max(0f, event.getRawX() - mDownX);
    }

    /** The finger has moved right past the touch slop, more sideways than up or down. */
    boolean shouldStart(MotionEvent event) {
        float dx = event.getRawX() - mDownX;
        float dy = Math.abs(event.getRawY() - mDownY);
        return dx > mTouchSlop && dx > dy * 2f;
    }

    /** On ACTION_UP of a started swipe: far enough or fast enough to the right. */
    boolean isSwipe(MotionEvent event) {
        boolean far = distance(event) > mView.getWidth() / 3f;
        boolean fast = false;
        if (mVelocityTracker != null) {
            mVelocityTracker.computeCurrentVelocity(1000);
            fast = mVelocityTracker.getXVelocity() > mMinFlingVelocity && distance(event) > mTouchSlop;
        }
        return far || fast;
    }

    void recycle() {
        if (mVelocityTracker != null) {
            mVelocityTracker.recycle();
            mVelocityTracker = null;
        }
    }
}
