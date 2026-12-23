package com.dodo.common;

/** A value that can never be accepted. */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
