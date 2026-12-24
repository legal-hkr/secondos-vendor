package sh.hnet.watch.compat;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;

/**
 * Whether an app really has the service it speaks for. What an app says goes on to the launcher only then: a made-up
 * name can be of any length, and a broadcast too large to deliver takes its receiver down.
 */
final class Offered {
    private Offered() {
    }

    /** The service must answer to {@code action}, which the manifest's queries name: other apps are seen from here only so. */
    static boolean by(Context context, String action, ComponentName service) {
        for (ResolveInfo found : context.getPackageManager().queryIntentServices(new Intent(action).setPackage(service.getPackageName()), 0)) {
            if (found.serviceInfo.name.equals(service.getClassName())) {
                return true;
            }
        }
        return false;
    }
}
