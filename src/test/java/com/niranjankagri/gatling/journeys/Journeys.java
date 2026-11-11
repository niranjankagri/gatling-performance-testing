package com.niranjankagri.gatling.journeys;

import com.niranjankagri.gatling.api.AuthApi;
import com.niranjankagri.gatling.api.CatalogApi;
import com.niranjankagri.gatling.api.OrderApi;
import com.niranjankagri.gatling.data.Feeders;
import io.gatling.javaapi.core.ScenarioBuilder;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.scenario;

/**
 * What a virtual user does, built from the endpoint objects. Simulations decide how many users and how they arrive;
 * journeys decide what each one does. Changing one never touches the other.
 */
public final class Journeys {

    private Journeys() {
    }

    /** A customer buys one product: log in, browse, think, order, check the order. Five requests, one order. */
    public static ScenarioBuilder shopper() {
        return scenario("Shopper")
                .feed(Feeders.customers())
                .feed(Feeders.quantities())
                .exec(AuthApi.logIn())
                .exec(CatalogApi.browseAndPickProduct())
                // Think time: real customers read the page before ordering
                .pause(Duration.ofMillis(200), Duration.ofMillis(800))
                .exec(OrderApi.placeOrder())
                .exec(OrderApi.readBackOrder());
    }

    /**
     * Only the checkout step, with no think time, logged in once per user. Used by the open-vs-closed comparison,
     * where the point is the payment bottleneck and nothing else.
     */
    public static ScenarioBuilder checkoutOnly(String name) {
        return scenario(name)
                .feed(Feeders.customers())
                .feed(Feeders.quantities())
                .exec(AuthApi.logIn())
                .exec(CatalogApi.browseAndPickProduct())
                .exec(OrderApi.placeOrder());
    }
}
