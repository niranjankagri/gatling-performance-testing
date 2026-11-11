package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import com.niranjankagri.gatling.journeys.Journeys;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.constantUsersPerSec;

/**
 * Open model: 100 new customers per second for 60 seconds, whether or not earlier ones are done. That is how traffic
 * on a public site behaves, and it is more than the about 80 checkouts per second the payment provider allows.
 * Every second the queue grows by about 20; the report shows response times climbing for as long as the test runs.
 * Compare {@link ClosedModelSimulation}.
 */
public class OpenModelSimulation extends ShopSimulation {

    {
        setUp(Journeys.checkoutOnly("Checkout (open: 100 per second)")
                .injectOpen(constantUsersPerSec(100).during(Duration.ofSeconds(60))))
                .protocols(Protocols.shopApi());
    }
}
