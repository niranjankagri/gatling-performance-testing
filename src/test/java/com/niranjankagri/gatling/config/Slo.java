package com.niranjankagri.gatling.config;

import io.gatling.javaapi.core.Assertion;

import java.util.List;

import static io.gatling.javaapi.core.CoreDsl.details;
import static io.gatling.javaapi.core.CoreDsl.global;

/**
 * Service level objectives, written as Gatling assertions. When one is missed Gatling exits with an error and the
 * Maven build (and the CI job) fails: no separate results parser is needed to turn a slow p95 into a red build.
 */
public final class Slo {

    /** p95 of all requests. */
    public static final int P95_MILLIS = 300;
    /** p99 of placing an order, the slowest step (it waits for the payment provider). */
    public static final int ORDER_P99_MILLIS = 500;
    public static final double MIN_SUCCESS_PERCENT = 99.0;

    private Slo() {
    }

    /** The objectives the smoke and load tests must meet. */
    public static List<Assertion> objectives() {
        return List.of(
                global().successfulRequests().percent().gte(MIN_SUCCESS_PERCENT),
                global().responseTime().percentile(95.0).lt(P95_MILLIS),
                details("Place order").responseTime().percentile(99.0).lt(ORDER_P99_MILLIS));
    }
}
