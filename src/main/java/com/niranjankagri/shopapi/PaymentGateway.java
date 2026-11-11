package com.niranjankagri.shopapi;

import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stand-in for an external payment provider: 4 connections, 50 ms per payment. That caps checkout at about
 * 4 / 0.05 s = 80 orders per second, whatever the number of server threads. The load tests are about how that limit
 * shows up (or hides) under different kinds of load.
 *
 * <p>The payment time can be changed with the {@code PAYMENT_MILLIS} environment variable. The {@code regression}
 * profile of scripts/run.sh sets 250 ms (a provider five times slower) to prove the load test's SLO gate fails.
 *
 * <p>Requests above the limit wait in line for a connection (a fair semaphore, first come first served). The gateway
 * counts how many are waiting, so {@code GET /stats} can show the queue that built up during a test.
 */
final class PaymentGateway {

    static final int CONNECTIONS = 4;
    static final long DEFAULT_PAYMENT_MILLIS = 50;

    private final long paymentMillis;

    private final Semaphore connections = new Semaphore(CONNECTIONS, true);
    private final AtomicInteger waiting = new AtomicInteger();
    private final AtomicInteger peakWaiting = new AtomicInteger();

    PaymentGateway(long paymentMillis) {
        this.paymentMillis = paymentMillis;
    }

    /** Takes a payment: waits for a free connection, then the provider's time (50 ms unless configured). */
    void charge() throws InterruptedException {
        peakWaiting.accumulateAndGet(waiting.incrementAndGet(), Math::max);
        connections.acquire();
        waiting.decrementAndGet();
        try {
            Thread.sleep(paymentMillis);
        } finally {
            connections.release();
        }
    }

    int waiting() {
        return waiting.get();
    }

    int peakWaiting() {
        return peakWaiting.get();
    }

    void resetPeak() {
        peakWaiting.set(waiting.get());
    }
}
