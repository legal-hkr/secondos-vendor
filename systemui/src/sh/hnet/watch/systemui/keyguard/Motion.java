package sh.hnet.watch.systemui.keyguard;

import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * Wear Material 3's standard motion scheme, the default one (androidx.wear.compose.material3 1.7.2, MotionScheme.kt),
 * for Views: springs without bounce, told apart by their stiffness.
 */
final class Motion {

    static final float DEFAULT_SPATIAL = 500f;
    static final float DEFAULT_EFFECTS = 500f;
    static final float FAST_EFFECTS = 1400f;
    static final float SLOW_EFFECTS = 260f;

    private Motion() {
    }

    /** Moves a view's {@code property} to {@code target}. */
    static SpringAnimation spring(View view, DynamicAnimation.ViewProperty property, float target, float stiffness) {
        return with(new SpringAnimation(view, property), target, stiffness);
    }

    /** Moves a value that its view draws from, a fraction or an angle, to {@code target}. */
    static SpringAnimation spring(FloatValueHolder value, float target, float stiffness) {
        return with(new SpringAnimation(value), target, stiffness)
                .setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
    }

    private static SpringAnimation with(SpringAnimation animation, float target, float stiffness) {
        return animation.setSpring(new SpringForce(target).setStiffness(stiffness)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY));
    }
}
