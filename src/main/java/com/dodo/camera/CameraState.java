package com.dodo.camera;

public enum CameraState {
    OFF,
    /** Waiting for the source to answer. */
    CONNECTING,
    WATCHING,
    /** The source does not answer. A live source is tried again. */
    FAILED,
    /** The video has finished. */
    ENDED
}
