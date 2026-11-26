package org.telegram.messenger;

import android.os.Handler;
import android.os.Looper;

/** Messa: asosiy oqimda bajarish yordamchilari (WebRTC kodi uchun). */
public final class AndroidUtilities {
    private static final Handler main = new Handler(Looper.getMainLooper());
    public static void runOnUIThread(Runnable r) { runOnUIThread(r, 0); }
    public static void runOnUIThread(Runnable r, long delay) { if (delay == 0 && Looper.myLooper() == Looper.getMainLooper()) r.run(); else main.postDelayed(r, delay); }
    public static void cancelRunOnUIThread(Runnable r) { main.removeCallbacks(r); }
}
