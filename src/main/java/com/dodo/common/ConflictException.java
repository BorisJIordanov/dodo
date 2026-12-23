package com.dodo.common;

/** The request makes sense, but not in the current state of things. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
