package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import com.niranjankagri.gatling.journeys.Journeys;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.incrementUsersPerSec;

/**
 * Capacity: checkouts arrive at 20, 35, 50, 65, 80, 95 and 110 per second, 15 seconds per step. The report shows
 * where response times leave the floor: that step is the capacity. No assertions; this test measures, it does not
 * gate (CI runs it weekly and on demand).
 */
public class CapacitySimulation extends ShopSimulation {

    {
        setUp(Journeys.checkoutOnly("Checkout").injectOpen(
                incrementUsersPerSec(15)
                        .times(7)
                        .eachLevelLasting(Duration.ofSeconds(15))
                        .separatedByRampsLasting(Duration.ofSeconds(3))
                        .startingFrom(20)))
                .protocols(Protocols.shopApi());
    }
}
