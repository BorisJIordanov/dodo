package com.dodo.camera;

import java.time.Instant;

/**
 * @param problem    why the camera failed, or null
 * @param lastPlate  the last recognised plate, or null
 * @param lastResult what was done with that car, or null
 * @param lastSeenAt when that was, or null
 */
public record CameraStatus(CameraState state, String problem, String lastPlate, String lastResult,
        Instant lastSeenAt) {

    static final CameraStatus OFF = new CameraStatus(CameraState.OFF, null, null, null, null);

    CameraStatus now(CameraState newState, String newProblem) {
        return new CameraStatus(newState, newProblem, lastPlate, lastResult, lastSeenAt);
    }

    CameraStatus recognised(String plate, String result, Instant at) {
        return new CameraStatus(state, problem, plate, result, at);
    }
}
