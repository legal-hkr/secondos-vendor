package sh.hnet.watch.compat;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;

import java.util.Arrays;

/**
 * An app's tile has something new: androidx's TileService.getUpdater says so to Wear OS's home, in a service bound
 * for that word (TileUpdateRequesterService: transaction codes and parameters as the library's AIDL). It is passed on
 * to the launcher – the host of the tiles –, which asks the app again while its tile is looked at.
 *
 * As on Wear OS an app speaks only for its own tiles: the tile's package must be the caller's. Nothing else of the
 * request is used.
 */
public final class TileUpdateService extends Service {
    private static final String TAG = "TileUpdateService";
    private static final String DESCRIPTOR = "androidx.wear.tiles.TileUpdateRequesterService";
    private static final int GET_API_VERSION = 1;
    private static final int REQUEST_UPDATE = 2;
    private static final int API_VERSION = 1;
    private static final String ACTION_BIND_TILE_PROVIDER = "androidx.wear.tiles.action.BIND_TILE_PROVIDER";

    // The launcher's (LauncherApplication)
    private static final String LAUNCHER = "sh.hnet.watch.launcher";
    private static final String ACTION_TILE_CHANGED = "sh.hnet.watch.launcher.action.TILE_CHANGED";
    private static final String EXTRA_TILE = "sh.hnet.watch.launcher.extra.TILE";

    private final Binder binder = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code == INTERFACE_TRANSACTION) {
                reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code != GET_API_VERSION && code != REQUEST_UPDATE) {
                return false;
            }
            data.enforceInterface(DESCRIPTOR);
            if (code == GET_API_VERSION) {
                reply.writeNoException();
                reply.writeInt(API_VERSION);
                return true;
            }
            // requestUpdate, one-way: the tile's service, then the request, of which nothing is needed
            changed(data.readInt() != 0 ? ComponentName.CREATOR.createFromParcel(data) : null, Binder.getCallingUid());
            return true;
        }
    };

    private void changed(ComponentName tile, int uid) {
        // An app's own tiles are seen from here by the manifest's <queries>
        String[] caller = getPackageManager().getPackagesForUid(uid);
        if (tile == null || caller == null || !Arrays.asList(caller).contains(tile.getPackageName())) {
            Log.w(TAG, "Not the caller's own tile");
            return;
        }
        // As the service itself, not as who called it: the launcher takes the word from this package only
        long identity = Binder.clearCallingIdentity();
        try {
            if (Offered.by(this, ACTION_BIND_TILE_PROVIDER, tile)) {
                sendBroadcast(new Intent(ACTION_TILE_CHANGED).setPackage(LAUNCHER).putExtra(EXTRA_TILE, tile));
            }
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
