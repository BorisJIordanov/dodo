package com.dodo.recognition;

public enum MatchType {
    EXACT,
    CLOSEST,
    /** Nothing is close enough, or several cars are equally close. An operator decides. */
    NONE
}
