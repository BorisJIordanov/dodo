package com.dodo.camera;

/** Where a camera takes its picture from. */
public enum SourceKind {
    /** A camera connected to this computer. The address is its number, starting from 0. */
    WEBCAM,
    /** A network camera, for example a phone with a camera app. The address is an http or rtsp link. */
    STREAM,
    /** A video on this computer. The address is its path. */
    FILE,
    /** The address is the link to the video. */
    YOUTUBE;

    /** Whether the picture comes back after an interruption, unlike a video that has finished. */
    boolean isLive() {
        return this == WEBCAM || this == STREAM;
    }
}
