package com.google.android.clockwork.ambient;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

/**
 * Watch faces made for Wear OS use this class to offer "ambient lite": while the
 * screen is dimmed, the face hands over a bitmap that a display co-processor
 * shows while the main processor sleeps. The class name and its public members
 * are fixed by those faces (interoperability); the implementation is SecondOS's
 * own.
 *
 * SecondOS does not offer ambient lite yet: the manager never enters it, so
 * the callbacks are never called and faces draw their ambient mode themselves.
 */
public class WatchFaceManager {
    private static final String TAG = "WatchFaceManager";

    /** Calls from the system to a face, answered through an {@link AsyncStatusCallback}. */
    public interface AsyncCallback {
        void beginAmbientLite(Bitmap background, AsyncStatusCallback status);

        void preExitAmbientLite();

        void exitAmbientLite(AsyncStatusCallback status);

        void expireAmbientLite(AsyncStatusCallback status);
    }

    /** The synchronous form of {@link AsyncCallback}. */
    public interface Callback {
        void beginAmbientLite(Bitmap background);

        void preExitAmbientLite();

        void exitAmbientLite();

        void expireAmbientLite();
    }

    /** A face's answer to a call of {@link AsyncCallback}. */
    public static class AsyncStatusCallback {
        AsyncStatusCallback() {
        }

        public void reportSuccess() {
        }

        public void reportFailure() {
        }
    }

    private final Context mContext;

    public WatchFaceManager(Context context, AsyncCallback callback) {
        mContext = context;
    }

    public WatchFaceManager(Context context, Callback callback) {
        mContext = context;
    }

    public void onWatchFaceServiceCreate() {
        Log.i(TAG, "Ambient lite not available: " + mContext.getPackageName());
    }

    public void onWatchFaceServiceDestroy() {
    }

    public void reset() {
    }

    public boolean isInAmbientLite() {
        return false;
    }

    public Bitmap getAmbientLiteBackground() {
        return null;
    }
}
