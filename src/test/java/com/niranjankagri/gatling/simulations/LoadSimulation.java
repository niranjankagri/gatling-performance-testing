package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import com.niranjankagri.gatling.config.Slo;
import com.niranjankagri.gatling.journeys.Journeys;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.constantUsersPerSec;
import static io.gatling.javaapi.core.CoreDsl.rampUsersPerSec;

/**
 * Load: the expected busy hour, 20 new customers per second (20 orders per second, a quarter of the checkout
 * capacity). Open model: customers arrive at that rate whether or not the shop is keeping up, as real ones do.
 * Fails the build if the {@link Slo service level objectives} are missed.
 */
public class LoadSimulation extends ShopSimulation {

    {
        setUp(Journeys.shopper().injectOpen(
                rampUsersPerSec(1).to(20).during(Duration.ofSeconds(20)),
                constantUsersPerSec(20).during(Duration.ofSeconds(40))))
                .protocols(Protocols.shopApi())
                .assertions(Slo.objectives());
    }
}
