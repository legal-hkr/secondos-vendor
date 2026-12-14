package sh.hnet.watch.compat;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;

/**
 * The complication data source info service that androidx.wear.watchface asks Wear OS's home for
 * (IProviderInfoService: transaction codes and reply format as the library's AIDL). SecondOS has no complication
 * data sources yet: no source for any slot, API version 1, no preview data. With an answer the faces' editors
 * finish and hand back the committed style; without one they time out and drop it.
 */
public final class ComplicationInfoService extends Service {
    private static final String DESCRIPTOR = "android.support.wearable.complications.IProviderInfoService";
    private static final int GET_PROVIDER_INFOS = 1;
    private static final int GET_API_VERSION = 2;
    private static final int REQUEST_PREVIEW_COMPLICATION_DATA = 3;
    private static final int API_VERSION = 1;

    private final Binder binder = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code == INTERFACE_TRANSACTION) {
                reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code < GET_PROVIDER_INFOS || code > REQUEST_PREVIEW_COMPLICATION_DATA) {
                return false;
            }
            data.enforceInterface(DESCRIPTOR);
            reply.writeNoException();
            switch (code) {
                case GET_PROVIDER_INFOS:
                    // ComplicationProviderInfo[]: none (null array)
                    reply.writeTypedArray((Parcelable[]) null, 0);
                    break;
                case GET_API_VERSION:
                    reply.writeInt(API_VERSION);
                    break;
                default:
                    // requestPreviewComplicationData: false, no preview will come
                    reply.writeInt(0);
                    break;
            }
            return true;
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
