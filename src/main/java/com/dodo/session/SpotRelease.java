package com.dodo.session;

/** When the spot becomes free after a car leaves. */
public enum SpotRelease {
    IMMEDIATELY,
    /** An operator first confirms that the spot is empty, because the plate match was uncertain. */
    AFTER_CHECK
}
