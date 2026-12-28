package com.example.aftersale.agent;

public class OpenAiException extends RuntimeException {
    private final boolean timeout;

    public OpenAiException(String message, boolean timeout) {
        super(message);
        this.timeout = timeout;
    }

    public OpenAiException(String message, Throwable cause, boolean timeout) {
        super(message, cause);
        this.timeout = timeout;
    }

    public boolean isTimeout() {
        return timeout;
    }
}
