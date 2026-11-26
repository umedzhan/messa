package org.telegram.messenger;

import android.util.Log;

/** Messa: WebRTC/tgcalls Java kodi uchun Telegram FileLog o'rinbosari. */
public final class FileLog {
    private static final String TAG = "tgcalls";
    public static void d(String m) { Log.d(TAG, m); }
    public static void w(String m) { Log.w(TAG, m); }
    public static void e(String m) { Log.e(TAG, m); }
    public static void e(Throwable t) { Log.e(TAG, "error", t); }
    public static void e(String m, Throwable t) { Log.e(TAG, m, t); }
}
