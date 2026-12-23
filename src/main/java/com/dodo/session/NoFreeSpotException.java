package com.dodo.session;

public final class NoFreeSpotException extends RuntimeException {

    public NoFreeSpotException() {
        super("There is no free spot");
    }
}
