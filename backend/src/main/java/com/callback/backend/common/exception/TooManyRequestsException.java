package com.callback.backend.common.exception;

/** Za częste żądanie → 429 z nagłówkiem {@code Retry-After}. */
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super(retryAfterSeconds <= 120
                ? "Nowy kod możesz wysłać za " + retryAfterSeconds + " s."
                : "Wysłaliśmy już za dużo kodów na ten numer. Spróbuj ponownie jutro.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
