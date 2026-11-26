package org.telegram.messenger.voip;

import org.webrtc.VideoFrame;
import org.webrtc.VideoSink;

import java.util.concurrent.CopyOnWriteArrayList;

/** Messa: Telegram VoIPService'ning WebRTC Java kodi ishlatadigan qismi. */
public class VoIPService {
    private static volatile VoIPService shared;
    public static VoIPService getSharedInstance() { return shared; }
    public void stopScreenCapture() {}
    public void onCameraFirstFrameAvailable() {}
    public void setSwitchingCamera(boolean switching, boolean front) {}

    /** Bitta manbadan bir nechta ko'rinishga kadr tarqatish (masalan, katta va kichik oyna). */
    public static class ProxyVideoSink implements VideoSink {
        private final CopyOnWriteArrayList<VideoSink> targets = new CopyOnWriteArrayList<>();
        private final CopyOnWriteArrayList<VideoSink> backgrounds = new CopyOnWriteArrayList<>();
        @Override public void onFrame(VideoFrame frame) {
            for (VideoSink s : targets) s.onFrame(frame);
            for (VideoSink s : backgrounds) s.onFrame(frame);
        }
        public void setTarget(VideoSink t) { targets.clear(); if (t != null) targets.add(t); }
        public void addTarget(VideoSink t) { if (t != null && !targets.contains(t)) targets.add(t); }
        public void removeTarget(VideoSink t) { targets.remove(t); }
        public void addBackground(VideoSink t) { if (t != null && !backgrounds.contains(t)) backgrounds.add(t); }
        public void removeBackground(VideoSink t) { backgrounds.remove(t); }
        public void release() { targets.clear(); backgrounds.clear(); }
    }
}
