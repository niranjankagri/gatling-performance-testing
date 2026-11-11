package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import com.niranjankagri.gatling.journeys.Journeys;

import static io.gatling.javaapi.core.CoreDsl.atOnceUsers;
import static io.gatling.javaapi.core.CoreDsl.global;

/**
 * Smoke: three customers, once each. Not about speed: it proves the journey works end to end (log in, browse,
 * order, read back) before any heavier test spends minutes on a broken build. CI runs it first, as a gate.
 */
public class SmokeSimulation extends ShopSimulation {

    {
        setUp(Journeys.shopper().injectOpen(atOnceUsers(3)))
                .protocols(Protocols.shopApi())
                .assertions(global().failedRequests().count().is(0L));
    }
}
