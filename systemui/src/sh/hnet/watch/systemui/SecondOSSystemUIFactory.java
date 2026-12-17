package sh.hnet.watch.systemui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;

import com.android.internal.widget.LockPatternUtils;
import com.android.keyguard.KeyguardUpdateMonitor;
import com.android.keyguard.ViewMediatorCallback;
import com.android.systemui.Dependency;
import com.android.systemui.SystemUIFactory;
import com.android.systemui.keyguard.DismissCallbackRegistry;
import com.android.systemui.plugins.FalsingManager;
import com.android.systemui.statusbar.phone.KeyguardBouncer;
import com.android.systemui.statusbar.phone.KeyguardBypassController;
import com.android.systemui.statusbar.policy.KeyguardStateController;

import sh.hnet.watch.systemui.keyguard.WatchKeyguardBouncer;

/**
 * SecondOS's SystemUI factory (config_systemUIFactoryComponent): AOSP's, with the watch's keyguard bouncer. AOSP
 * builds the bouncer through this factory so that a device's SystemUI can supply its own
 * ({@link SystemUIFactory#createKeyguardBouncer}); everything else, the Dagger graph included, is AOSP's.
 */
public class SecondOSSystemUIFactory extends SystemUIFactory {

    @Override
    public KeyguardBouncer createKeyguardBouncer(Context context, ViewMediatorCallback callback,
            LockPatternUtils lockPatternUtils, ViewGroup container,
            DismissCallbackRegistry dismissCallbackRegistry,
            KeyguardBouncer.BouncerExpansionCallback expansionCallback,
            KeyguardStateController keyguardStateController, FalsingManager falsingManager,
            KeyguardBypassController bypassController) {
        // The same arguments as AOSP's factory passes to its KeyguardBouncer
        return new WatchKeyguardBouncer(context, callback, lockPatternUtils, container,
                dismissCallbackRegistry, falsingManager, expansionCallback, keyguardStateController,
                Dependency.get(KeyguardUpdateMonitor.class), bypassController,
                new Handler(Looper.getMainLooper()));
    }
}
