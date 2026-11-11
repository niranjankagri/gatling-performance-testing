package com.niranjankagri.gatling.simulations;

import com.niranjankagri.gatling.config.Protocols;
import io.gatling.javaapi.core.Simulation;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Base class of the simulations. Gatling measures from the client side; this adds the server's side: before the run
 * it resets the API's payment-queue peak, after the run it prints the API's {@code /stats} (orders placed, longest
 * payment queue). scripts/run.sh copies that line into the CI summary.
 */
abstract class ShopSimulation extends Simulation {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @Override
    public void before() {
        call("POST", "/stats/reset");
    }

    @Override
    public void after() {
        System.out.println("SERVER_STATS " + getClass().getSimpleName() + " " + call("GET", "/stats"));
    }

    private static String call(String method, String path) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(Protocols.BASE_URL + path))
                    .method(method, HttpRequest.BodyPublishers.noBody()).build();
            return CLIENT.send(request, HttpResponse.BodyHandlers.ofString()).body();
        } catch (IOException e) {
            throw new IllegalStateException("Shop API not reachable at " + Protocols.BASE_URL
                    + " (start it with scripts/run.sh)", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
