package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.util.AttributeSet;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.android.keyguard.PasswordTextView;
import com.android.systemui.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The PIN as it is typed (Settings SPEC §3.11): "PIN" until the first digit, then one shape per digit – 17 dp, 7 dp
 * apart, centred, in {@code primary} – drawn at random from Material 3 Expressive's shapes, never the same as the
 * previous one. A shape appears and goes with the motion scheme's fast effects (scale and fade); no digit is ever
 * drawn. The PIN itself stays AOSP's PasswordTextView's (the text the keyguard checks, its accessibility); only the
 * drawing is this view's.
 */
public class ShapeEntryView extends PasswordTextView {

    /** Told after each digit typed (the pad checks the PIN once it has the stored length). */
    public interface DigitListener {
        void onDigitAppended();
    }

    // Wear M3 MotionScheme fastEffectsSpec(): spring(Spring.DampingRatioNoBouncy, stiffness 1400)
    private static final float FAST_EFFECTS_STIFFNESS = 1400f;
    private static final float FAST_EFFECTS_DAMPING = SpringForce.DAMPING_RATIO_NO_BOUNCY;
    // Wear M3 titleSmall's weight (a variable-font weight; the platform picks its nearest)
    private static final int LABEL_WEIGHT = 550;

    private final int[] mPool;
    private final Random mRandom = new Random();
    private final List<Shape> mShapes = new ArrayList<>();
    private final float mShapeSize;
    private final float mGap;
    private final TextPaint mLabelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final String mLabel;
    private DigitListener mDigitListener;

    public ShapeEntryView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray pool = getResources().obtainTypedArray(R.array.secondos_pin_shapes);
        try {
            mPool = new int[pool.length()];
            for (int i = 0; i < mPool.length; i++) {
                mPool[i] = pool.getResourceId(i, 0);
            }
        } finally {
            pool.recycle();
        }
        mShapeSize = getResources().getDimension(R.dimen.secondos_kg_shape_size);
        mGap = getResources().getDimension(R.dimen.secondos_kg_shape_gap);
        mLabel = getResources().getString(R.string.secondos_kg_label_pin);
        mLabelPaint.setTextSize(getResources().getDimension(R.dimen.secondos_kg_label_text));
        mLabelPaint.setColor(context.getColor(R.color.secondos_kg_on_surface_variant));
        mLabelPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, LABEL_WEIGHT, false));
        mLabelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setDigitListener(DigitListener listener) {
        mDigitListener = listener;
    }

    @Override
    public void append(char c) {
        super.append(c);
        int index = nextShape();
        Shape shape = new Shape(index, getContext().getDrawable(mPool[index]).mutate());
        mShapes.add(shape);
        shape.mSpring.animateToFinalPosition(1f);
        if (mDigitListener != null) {
            mDigitListener.onDigitAppended();
        }
    }

    @Override
    public void deleteLastChar() {
        int before = getText().length();
        super.deleteLastChar();
        if (getText().length() < before) {
            for (int i = mShapes.size() - 1; i >= 0; i--) {
                Shape shape = mShapes.get(i);
                if (!shape.mLeaving) {
                    shape.leave();
                    break;
                }
            }
        }
    }

    @Override
    public void reset(boolean animated, boolean announce) {
        super.reset(animated, announce);
        for (Shape shape : new ArrayList<>(mShapes)) {
            if (animated) {
                shape.leave();
            } else {
                shape.cancel();
            }
        }
        if (!animated) {
            mShapes.clear();
            invalidate();
        }
    }

    /**
     * A shape other than the previous digit's – the one now last in the row, after a Delete too (SPEC: never the
     * same twice in a row).
     */
    private int nextShape() {
        int previous = -1;
        for (int i = mShapes.size() - 1; i >= 0; i--) {
            if (!mShapes.get(i).mLeaving) {
                previous = mShapes.get(i).mIndex;
                break;
            }
        }
        if (previous < 0) {
            return mRandom.nextInt(mPool.length);
        }
        // One of the others, each as likely
        int next = mRandom.nextInt(mPool.length - 1);
        return next >= previous ? next + 1 : next;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cy = getHeight() / 2f;
        if (mShapes.isEmpty()) {
            Paint.FontMetrics metrics = mLabelPaint.getFontMetrics();
            canvas.drawText(mLabel, getWidth() / 2f, cy - (metrics.ascent + metrics.descent) / 2f, mLabelPaint);
            return;
        }
        // Each shape takes its room as it grows (and gives it back as it goes), so the row stays centred and the
        // others slide over; more than fit (a long PIN of unknown length) are made smaller
        float total = 0f;
        for (int i = 0; i < mShapes.size(); i++) {
            float progress = mShapes.get(i).mProgress;
            total += progress * mShapeSize + (i > 0 ? progress * mGap : 0f);
        }
        float available = getWidth() - getPaddingLeft() - getPaddingRight();
        float scale = total > available ? available / total : 1f;
        float x = getWidth() / 2f - total * scale / 2f;
        for (int i = 0; i < mShapes.size(); i++) {
            Shape shape = mShapes.get(i);
            float progress = shape.mProgress;
            if (i > 0) {
                x += progress * mGap * scale;
            }
            float slot = progress * mShapeSize * scale;
            float half = slot / 2f;
            float centre = x + half;
            shape.mDrawable.setBounds(Math.round(centre - half), Math.round(cy - half),
                    Math.round(centre + half), Math.round(cy + half));
            shape.mDrawable.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, progress))));
            shape.mDrawable.draw(canvas);
            x += slot;
        }
    }

    /**
     * One digit's shape: its place in the pool, its drawable and its progress, 0 (gone) to 1 (shown), on the fast
     * effects spring.
     */
    private final class Shape {
        final int mIndex;
        final Drawable mDrawable;
        final FloatValueHolder mValue = new FloatValueHolder(0f);
        final SpringAnimation mSpring;
        float mProgress;
        boolean mLeaving;

        Shape(int index, Drawable drawable) {
            mIndex = index;
            mDrawable = drawable;
            mSpring = new SpringAnimation(mValue);
            mSpring.setSpring(new SpringForce(1f)
                    .setStiffness(FAST_EFFECTS_STIFFNESS)
                    .setDampingRatio(FAST_EFFECTS_DAMPING));
            mSpring.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
            mSpring.addUpdateListener((animation, value, velocity) -> {
                mProgress = value;
                invalidate();
            });
            mSpring.addEndListener((animation, canceled, value, velocity) -> {
                if (mLeaving && !canceled) {
                    mShapes.remove(this);
                    invalidate();
                }
            });
        }

        void leave() {
            mLeaving = true;
            mSpring.animateToFinalPosition(0f);
        }

        void cancel() {
            mLeaving = true;
            mSpring.cancel();
        }
    }
}
