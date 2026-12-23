package com.dodo.camera;

import java.io.IOException;

/** A problem with a source, explained in words that can be shown to the staff. */
class CameraException extends IOException {

    CameraException(String message) {
        super(message);
    }
}
