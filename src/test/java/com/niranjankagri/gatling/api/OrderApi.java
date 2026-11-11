package com.niranjankagri.gatling.api;

import io.gatling.javaapi.core.ChainBuilder;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jmesPath;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/** {@code POST /orders} and {@code GET /orders/{id}}. Both need the token saved by {@link AuthApi#logIn()}. */
public final class OrderApi {

    private OrderApi() {
    }

    /** Orders {@code #{quantity}} of {@code #{sku}}; saves {@code orderId} and {@code totalCents}. */
    public static ChainBuilder placeOrder() {
        return exec(http("Place order")
                .post("/orders")
                .header("Authorization", "Bearer #{token}")
                .body(StringBody("{\"sku\":\"#{sku}\",\"quantity\":#{quantity}}"))
                .check(status().is(201))
                .check(jmesPath("id").saveAs("orderId"))
                .check(jmesPath("totalCents").ofInt().saveAs("totalCents")));
    }

    /**
     * Reads the order back and checks it is the one just placed. Under load a wrong answer is as bad as a slow one;
     * checking the content (not just "200") catches a mixed-up or lost order.
     */
    public static ChainBuilder readBackOrder() {
        return exec(http("Read order")
                .get("/orders/#{orderId}")
                .header("Authorization", "Bearer #{token}")
                .check(status().is(200))
                .check(jmesPath("sku").isEL("#{sku}"))
                .check(jmesPath("totalCents").ofInt().isEL("#{totalCents}")));
    }
}
