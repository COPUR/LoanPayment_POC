package com.alico.currentaccount.exception;

public class LockContentionException extends RuntimeException {
    public LockContentionException(String message, Throwable cause) {
        super(message, cause);
    }
}
