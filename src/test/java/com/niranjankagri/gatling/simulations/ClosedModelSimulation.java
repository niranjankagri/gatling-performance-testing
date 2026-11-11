package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import com.niranjankagri.gatling.journeys.Journeys;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.constantConcurrentUsers;

/**
 * Closed model: always exactly 40 customers in the shop; a new one comes in only when one leaves. This is how many
 * classic load tests are written ("40 users").
 *
 * <p>The catch: when the shop slows down, customers wait, so fewer new ones arrive. The test slows down with the
 * system and never builds a queue beyond 40. Compare {@link OpenModelSimulation}, which sends 100 per second, as real
 * traffic would; the README puts the two reports side by side.
 */
public class ClosedModelSimulation extends ShopSimulation {

    {
        setUp(Journeys.checkoutOnly("Checkout (closed: 40 users)")
                .injectClosed(constantConcurrentUsers(40).during(Duration.ofSeconds(60))))
                .protocols(Protocols.shopApi());
    }
}
