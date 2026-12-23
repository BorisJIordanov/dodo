package com.dodo.session;

import com.dodo.common.ConflictException;

public final class NoFreeSpotException extends ConflictException {

    public NoFreeSpotException() {
        super("There is no free spot");
    }
}
