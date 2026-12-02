package com.aspora.common;

public final class RequestHeaders {

    // the logged-in user; stands in for a real auth token in this exercise
    public static final String USER_ID = "X-User-Id";

    // client-generated id for one logical payment; retries reuse it so money moves only once
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private RequestHeaders() {}
}
