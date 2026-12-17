package sh.hnet.watch.systemui.keyguard;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;

import com.android.systemui.R;

/**
 * One line of text along the round screen's edge, as Wear Material 3's curved text: at the top it runs clockwise
 * (TimeText), at the bottom counter-clockwise so that it reads from left to right (the bottom arc of Settings SPEC
 * §2, 12), centred, {@code secondos_kg_arc_padding} from the edge, at most {@code secondosMaxSweep} degrees long and
 * ellipsized beyond (CurvedModifier.sizeIn(maxSweepDegrees) with TextOverflow.Ellipsis). The view covers the
 * circle; it draws nothing else and takes no touches.
 */
public class ArcTextView extends View {

    private final TextPaint mPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mOval = new RectF();
    private final boolean mBottom;
    private final float mMaxSweep;
    private final float mEdgePadding;
    private CharSequence mText = "";

    public ArcTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SecondOSArcText);
        try {
            mBottom = a.getBoolean(R.styleable.SecondOSArcText_secondosBottom, false);
            mMaxSweep = a.getFloat(R.styleable.SecondOSArcText_secondosMaxSweep, 70f);
            mPaint.setTextSize(a.getDimension(R.styleable.SecondOSArcText_secondosTextSize, 0f));
            mPaint.setColor(a.getColor(R.styleable.SecondOSArcText_secondosTextColor, 0));
            // Wear M3's arc styles are variable-font weights (560, 599); the platform picks the nearest weight of
            // its sans-serif, as it does for the Compose apps on this system
            mPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                    a.getInt(R.styleable.SecondOSArcText_secondosTextWeight, 400), false));
        } finally {
            a.recycle();
        }
        mEdgePadding = getResources().getDimension(R.dimen.secondos_kg_arc_padding);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setText(CharSequence text) {
        if (!TextUtils.equals(mText, text)) {
            mText = text;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (TextUtils.isEmpty(mText)) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float edge = Math.min(cx, cy) - mEdgePadding;
        Paint.FontMetrics metrics = mPaint.getFontMetrics();
        // The text's outer side (its top at the top of the screen, its bottom at the bottom) along the edge
        float baseline = mBottom ? edge - metrics.descent : edge + metrics.ascent;
        float available = (float) Math.toRadians(mMaxSweep) * baseline;
        CharSequence shown = TextUtils.ellipsize(mText, mPaint, available, TextUtils.TruncateAt.END);
        float width = mPaint.measureText(shown, 0, shown.length());
        float sweep = (float) Math.toDegrees(width / baseline);

        mOval.set(cx - baseline, cy - baseline, cx + baseline, cy + baseline);
        mPath.reset();
        if (mBottom) {
            mPath.addArc(mOval, 90f + sweep / 2f, -sweep);
        } else {
            mPath.addArc(mOval, 270f - sweep / 2f, sweep);
        }
        canvas.drawTextOnPath(shown.toString(), mPath, 0f, 0f, mPaint);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
