package com.theFit.domain.payment.client;

import lombok.Getter;

@Getter
public class TossProviderException extends RuntimeException {
    private final int statusCode;
    private final boolean definitiveRejection;
    private final boolean notFound;
    private final String providerCode;
    private final String operation;
    private final String exceptionClass;

    public TossProviderException(int statusCode, boolean definitiveRejection, boolean notFound, String providerCode) {
        this(statusCode, definitiveRejection, notFound, providerCode, "unknown", "TossProviderException");
    }

    public TossProviderException(int statusCode, boolean definitiveRejection, boolean notFound, String providerCode,
                                 String operation, String exceptionClass) {
        super("Toss Payments API request failed with status " + statusCode);
        this.statusCode = statusCode;
        this.definitiveRejection = definitiveRejection;
        this.notFound = notFound;
        this.providerCode = providerCode;
        this.operation = operation;
        this.exceptionClass = exceptionClass;
    }
}
