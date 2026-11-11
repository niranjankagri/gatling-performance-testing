package com.niranjankagri.gatling.data;

import io.gatling.javaapi.core.FeederBuilder;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static io.gatling.javaapi.core.CoreDsl.csv;

/** Test data for the virtual users. */
public final class Feeders {

    private Feeders() {
    }

    /**
     * The 100 test customers from {@code data/customers.csv}, handed out in turn and starting over at the end.
     * Circular, because a load test can have more virtual users than accounts; each login gets a fresh token anyway.
     */
    public static FeederBuilder<String> customers() {
        return csv("data/customers.csv").circular();
    }

    /** A quantity from 1 to 3 for each order: realistic baskets, and it varies the order totals the tests check. */
    public static Iterator<Map<String, Object>> quantities() {
        Supplier<Map<String, Object>> next = () -> Map.of("quantity", ThreadLocalRandom.current().nextInt(1, 4));
        return Stream.generate(next).iterator();
    }
}
