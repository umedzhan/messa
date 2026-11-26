package org.telegram.messenger;

import android.content.Context;

/** Messa: WebRTC kodi kutadigan global Context (MessaApp.onCreate da beriladi). */
public final class ApplicationLoader {
    public static volatile Context applicationContext;
}
