package com.dodo.session;

/** How a stay is priced. */
public enum SessionPricing {
    NORMAL,
    /** A subscription or a free permanent spot pays for the stay. */
    COVERED,
    /** The car stands on someone else's permanent spot. */
    PENALTY
}
