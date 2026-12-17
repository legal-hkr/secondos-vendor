package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import com.android.systemui.R;

/**
 * A key on the bezel, as the keyboard's `BezelBean` (keyboard SPEC §3.5, round/Shapes.kt): an arc 22 dp thick around
 * the centre line of radius 90 dp, stroked with round caps that stay within its angles, the icon upright at its
 * middle; the keyboard's key colors. The view covers the circle, but a touch counts only on the bean (with the
 * keyboard's 3 dp margin): one elsewhere passes on to the keys under it.
 */
public class BezelKeyView extends View {

    /** The keyboard's RoundPanel.BEAN_MARGIN. */
    private static final float TOUCH_MARGIN_DP = 3f;

    private final float mStart;
    private final float mEnd;
    private final Drawable mIcon;
    private final ColorStateList mContainerColor;
    private final ColorStateList mContentColor;
    private final float mRadius;
    private final float mThickness;
    private final int mIconSize;
    private final float mTouchMargin;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mOval = new RectF();

    public BezelKeyView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SecondOSBezelKey);
        try {
            mStart = a.getFloat(R.styleable.SecondOSBezelKey_secondosStartAngle, 0f);
            mEnd = a.getFloat(R.styleable.SecondOSBezelKey_secondosEndAngle, 0f);
            mIcon = a.getDrawable(R.styleable.SecondOSBezelKey_secondosIcon).mutate();
        } finally {
            a.recycle();
        }
        mContainerColor = context.getColorStateList(R.color.secondos_kg_key_container);
        mContentColor = context.getColorStateList(R.color.secondos_kg_key_content);
        mRadius = getResources().getDimension(R.dimen.secondos_kg_bean_radius);
        mThickness = getResources().getDimension(R.dimen.secondos_kg_bean_thickness);
        mIconSize = getResources().getDimensionPixelSize(R.dimen.secondos_kg_bean_icon);
        mTouchMargin = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, TOUCH_MARGIN_DP,
                getResources().getDisplayMetrics());
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeWidth(mThickness);
        setClickable(true);
        setFocusable(true);
    }

    /** Touches off the bean go to the views under this one, before any listener of this view sees them. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !onBean(event.getX(), event.getY())) {
            return false;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean onBean(float x, float y) {
        float dx = x - getWidth() / 2f;
        float dy = y - getHeight() / 2f;
        double r = Math.hypot(dx, dy);
        if (r < mRadius - mThickness / 2 - mTouchMargin || r > mRadius + mThickness / 2 + mTouchMargin) {
            return false;
        }
        // The margin as an angle at this radius; the angles may be given below 0° or above 180°
        float spare = (float) Math.toDegrees(mTouchMargin / mRadius);
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        for (float a : new float[] {angle - 360f, angle, angle + 360f}) {
            if (a >= mStart - spare && a <= mEnd + spare) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        int[] state = getDrawableState();
        float middle = (mStart + mEnd) / 2f;
        // The round caps' angle at each end, kept inside the bean's angles (the keyboard's Bean.arcStart/arcEnd)
        float cap = (float) Math.toDegrees(mThickness / 2 / mRadius);
        float arcStart = Math.min(mStart + cap, middle);
        float arcEnd = Math.max(mEnd - cap, middle);
        mPaint.setColor(mContainerColor.getColorForState(state, mContainerColor.getDefaultColor()));
        mOval.set(cx - mRadius, cy - mRadius, cx + mRadius, cy + mRadius);
        canvas.drawArc(mOval, arcStart, arcEnd - arcStart, false, mPaint);

        float ix = cx + mRadius * (float) Math.cos(Math.toRadians(middle));
        float iy = cy + mRadius * (float) Math.sin(Math.toRadians(middle));
        int half = mIconSize / 2;
        mIcon.setBounds(Math.round(ix) - half, Math.round(iy) - half, Math.round(ix) - half + mIconSize,
                Math.round(iy) - half + mIconSize);
        mIcon.setTint(mContentColor.getColorForState(state, mContentColor.getDefaultColor()));
        mIcon.draw(canvas);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
