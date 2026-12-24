package sh.hnet.watch.compat;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * An app's source of data for watch faces says it has something new: androidx's ComplicationDataSourceUpdateRequester
 * sends that to Wear OS's home by its package name, which on SecondOS is this package. The word is passed on to the
 * launcher – the host of the faces –, which asks the source again while a face shows it.
 *
 * As on Wear OS an app speaks only for its own sources: the request encloses a pending intent of the sender's, and
 * its creator must be the source's package. Nothing else of the request is used.
 */
public final class SourceUpdateReceiver extends BroadcastReceiver {
    // androidx ComplicationDataSourceUpdateRequester
    private static final String ACTION_REQUEST_UPDATE = "android.support.wearable.complications.ACTION_REQUEST_UPDATE";
    private static final String EXTRA_PROVIDER_COMPONENT = "android.support.wearable.complications.EXTRA_PROVIDER_COMPONENT";
    private static final String EXTRA_COMPLICATION_IDS = "android.support.wearable.complications.EXTRA_COMPLICATION_IDS";
    private static final String EXTRA_PENDING_INTENT = "android.support.wearable.complications.EXTRA_PENDING_INTENT";
    /** What a source's service answers to. */
    private static final String ACTION_SOURCE = "android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST";

    // The launcher's (LauncherApplication)
    private static final String LAUNCHER = "sh.hnet.watch.launcher";
    private static final String ACTION_SLOT_SOURCE_CHANGED = "sh.hnet.watch.launcher.action.SLOT_SOURCE_CHANGED";
    private static final String EXTRA_SOURCE = "sh.hnet.watch.launcher.extra.SOURCE";
    private static final String EXTRA_SOURCE_SLOTS = "sh.hnet.watch.launcher.extra.SOURCE_SLOTS";

    private static final int MAX_SLOTS = 32;

    @Override
    public void onReceive(Context context, Intent intent) {
        ComponentName source;
        PendingIntent sender;
        try {
            source = intent.getParcelableExtra(EXTRA_PROVIDER_COMPONENT);
            sender = intent.getParcelableExtra(EXTRA_PENDING_INTENT);
        } catch (RuntimeException e) {
            // Extras of another kind than the request has: not a request
            return;
        }
        if (source == null || sender == null || !source.getPackageName().equals(sender.getCreatorPackage()) || !Offered.by(context, ACTION_SOURCE, source)) {
            return;
        }
        Intent word = new Intent(ACTION_SLOT_SOURCE_CHANGED).setPackage(LAUNCHER).putExtra(EXTRA_SOURCE, source);
        if (ACTION_REQUEST_UPDATE.equals(intent.getAction())) {
            // For these slots only; without them the launcher asks for all the source's slots. A face has a handful
            // of slots: a list longer than that is no list of slots, and nothing an app made is passed on unmeasured
            // (review: a broadcast too large to deliver takes its receiver down)
            int[] slots = intent.getIntArrayExtra(EXTRA_COMPLICATION_IDS);
            if (slots != null && slots.length > MAX_SLOTS) {
                return;
            }
            if (slots != null) {
                word.putExtra(EXTRA_SOURCE_SLOTS, slots);
            }
        }
        context.sendBroadcast(word);
    }
}
