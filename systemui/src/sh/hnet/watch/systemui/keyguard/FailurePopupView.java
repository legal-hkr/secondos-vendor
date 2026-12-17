package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.android.systemui.R;

/**
 * "Wrong PIN" over the pad, as the failure pop-up of SecondOS Settings (Wear Material 3's ConfirmationDialog with
 * text, failure colors, the generic failure icon and the Reject haptic; Settings' FailurePopup, its text in lines
 * under the icon by the owner's choice of 16 Dec 2026) – drawn with Views, which Android 11's SystemUI is made of.
 *
 * <p>Wear M3's values (androidx.wear.compose.material3 1.7.2, ConfirmationDialog.kt): an 80 dp icon container in
 * onError at 80 %, turning from a circle into a 26 dp rounded square (shapes.large, defaultSpatialSpec) while it
 * turns from -45° upright (slowEffectsSpec), both 100 ms after it appears; the 52 dp icon in errorDim; the text in
 * titleMedium and onBackground, centred, at most three lines, fading in with fastEffectsSpec; the column centred, 12 %
 * of the width free at the sides; gone after 4 s (ConfirmationDialogDefaults.DurationMillis), or when swiped away
 * to the right as Wear's dialogs are. Touches don't reach the pad meanwhile.
 */
public class FailurePopupView extends View {

    /** ConfirmationDialogDefaults.DurationMillis. */
    private static final long DURATION_MS = 4000L;
    /** MotionTokens.DurationShort2: the delay before the container and the text animate. */
    private static final long ANIMATION_DELAY_MS = 100L;
    private static final float START_ANGLE = -45f;
    // Wear M3's standard MotionScheme (the default): spring stiffnesses, all without bounce
    private static final float DEFAULT_SPATIAL_STIFFNESS = 500f;
    private static final float SLOW_EFFECTS_STIFFNESS = 260f;
    private static final float FAST_EFFECTS_STIFFNESS = 1400f;
    /** titleMedium's weight (variable; the platform picks its nearest). */
    private static final int TEXT_WEIGHT = 550;
    private static final int MAX_LINES = 3;

    private final Paint mContainerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint mTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable mIcon;
    private final float mContainerSize;
    private final float mStartCorner;
    private final float mEndCorner;
    private final int mIconSize;
    private final float mSpacing;
    private final float mSide;
    private final RectF mRect = new RectF();
    private final SwipeRightDetector mSwipe;

    private final FloatValueHolder mShape = new FloatValueHolder(0f);
    private final FloatValueHolder mRotation = new FloatValueHolder(START_ANGLE);
    private final FloatValueHolder mTextAlpha = new FloatValueHolder(0f);
    private final SpringAnimation mShapeSpring;
    private final SpringAnimation mRotationSpring;
    private final SpringAnimation mTextSpring;
    private final SpringAnimation mExitSpring;

    private CharSequence mText = "";
    private StaticLayout mLayout;
    private boolean mSwiping;

    private final Runnable mAnimate = this::startAnimations;
    private final Runnable mTimeout = this::dismiss;

    public FailurePopupView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mContainerPaint.setColor(context.getColor(R.color.secondos_kg_failure_container));
        mTextPaint.setColor(context.getColor(R.color.secondos_kg_on_background));
        mTextPaint.setTextSize(getResources().getDimension(R.dimen.secondos_kg_failure_text));
        mTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, TEXT_WEIGHT, false));
        mIcon = context.getDrawable(R.drawable.secondos_ic_failure);
        mContainerSize = getResources().getDimension(R.dimen.secondos_kg_failure_container);
        mStartCorner = mContainerSize / 2f;
        mEndCorner = getResources().getDimension(R.dimen.secondos_kg_failure_corner);
        mIconSize = getResources().getDimensionPixelSize(R.dimen.secondos_kg_failure_icon);
        mSpacing = getResources().getDimension(R.dimen.secondos_kg_failure_spacing);
        mSide = getResources().getDimension(R.dimen.secondos_kg_failure_side);
        mSwipe = new SwipeRightDetector(this);

        mShapeSpring = spring(mShape, 1f, DEFAULT_SPATIAL_STIFFNESS);
        mRotationSpring = spring(mRotation, 0f, SLOW_EFFECTS_STIFFNESS);
        mTextSpring = spring(mTextAlpha, 1f, FAST_EFFECTS_STIFFNESS);
        mExitSpring = new SpringAnimation(this, DynamicAnimation.ALPHA, 0f);
        mExitSpring.getSpring().setStiffness(FAST_EFFECTS_STIFFNESS)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY);
        mExitSpring.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                hideNow();
            }
        });
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private SpringAnimation spring(FloatValueHolder holder, float target, float stiffness) {
        SpringAnimation spring = new SpringAnimation(holder);
        spring.setSpring(new SpringForce(target).setStiffness(stiffness)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY));
        spring.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
        spring.addUpdateListener((animation, value, velocity) -> invalidate());
        return spring;
    }

    /** Shows the pop-up with {@code text} for its duration. */
    public void show(CharSequence text) {
        mText = text;
        mLayout = null;
        cancelAll();
        mShape.setValue(0f);
        mRotation.setValue(START_ANGLE);
        mTextAlpha.setValue(0f);
        setAlpha(1f);
        setTranslationX(0f);
        setVisibility(VISIBLE);
        setContentDescription(text);
        announceForAccessibility(text);
        performHapticFeedback(HapticFeedbackConstants.REJECT);
        postDelayed(mAnimate, ANIMATION_DELAY_MS);
        postDelayed(mTimeout, DURATION_MS);
        invalidate();
    }

    public boolean isShowing() {
        return getVisibility() == VISIBLE;
    }

    /** Goes, fading out. */
    public void dismiss() {
        if (!isShowing()) {
            return;
        }
        removeCallbacks(mTimeout);
        mExitSpring.start();
    }

    /** Goes at once (the pad is paused or reset). */
    public void hideNow() {
        cancelAll();
        setVisibility(GONE);
        setAlpha(1f);
        setTranslationX(0f);
    }

    private void cancelAll() {
        removeCallbacks(mAnimate);
        removeCallbacks(mTimeout);
        mShapeSpring.cancel();
        mRotationSpring.cancel();
        mTextSpring.cancel();
        mExitSpring.cancel();
    }

    private void startAnimations() {
        mShapeSpring.start();
        mRotationSpring.start();
        mTextSpring.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        hideNow();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        mSwipe.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (!mSwiping && mSwipe.shouldStart(event)) {
                    mSwiping = true;
                }
                if (mSwiping) {
                    setTranslationX(mSwipe.distance(event));
                }
                break;
            case MotionEvent.ACTION_UP:
                if (mSwiping && mSwipe.isSwipe(event)) {
                    hideNow();
                } else {
                    setTranslationX(0f);
                }
                mSwiping = false;
                mSwipe.recycle();
                break;
            case MotionEvent.ACTION_CANCEL:
                setTranslationX(0f);
                mSwiping = false;
                mSwipe.recycle();
                break;
        }
        // Everything on the pop-up is the pop-up's: no key under it takes a touch
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(getContext().getColor(R.color.secondos_kg_background));
        int textWidth = Math.max(0, Math.round(getWidth() - 2 * mSide));
        if (mLayout == null || mLayout.getWidth() != textWidth) {
            mLayout = StaticLayout.Builder.obtain(mText, 0, mText.length(), mTextPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(MAX_LINES)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build();
        }
        // The column: the container, then the text between two spacings, centred as a whole
        float height = mContainerSize + mSpacing + mLayout.getHeight() + mSpacing;
        float top = (getHeight() - height) / 2f;
        float cx = getWidth() / 2f;
        float containerCy = top + mContainerSize / 2f;

        float corner = mStartCorner + (mEndCorner - mStartCorner) * mShape.getValue();
        float half = mContainerSize / 2f;
        canvas.save();
        canvas.rotate(mRotation.getValue(), cx, containerCy);
        mRect.set(cx - half, containerCy - half, cx + half, containerCy + half);
        canvas.drawRoundRect(mRect, corner, corner, mContainerPaint);
        canvas.restore();

        int iconHalf = mIconSize / 2;
        mIcon.setBounds(Math.round(cx) - iconHalf, Math.round(containerCy) - iconHalf,
                Math.round(cx) - iconHalf + mIconSize, Math.round(containerCy) - iconHalf + mIconSize);
        mIcon.draw(canvas);

        canvas.save();
        canvas.translate(mSide, top + mContainerSize + mSpacing);
        mTextPaint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, mTextAlpha.getValue()))));
        mLayout.draw(canvas);
        canvas.restore();
    }
}
