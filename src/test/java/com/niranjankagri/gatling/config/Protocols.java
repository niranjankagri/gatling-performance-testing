package com.niranjankagri.gatling.config;

import io.gatling.javaapi.http.HttpProtocolBuilder;

import static io.gatling.javaapi.http.HttpDsl.http;

/** HTTP settings shared by every simulation. One place, so a new simulation cannot forget the JSON headers. */
public final class Protocols {

    /** Set by the Maven plugin from the {@code baseUrl} property (pom.xml); scripts/run.sh starts the API there. */
    public static final String BASE_URL = System.getProperty("baseUrl", "http://localhost:8088");

    private Protocols() {
    }

    public static HttpProtocolBuilder shopApi() {
        return http.baseUrl(BASE_URL)
                .acceptHeader("application/json")
                .contentTypeHeader("application/json")
                // A test user is a customer with an app, not a browser: no cookies or caching to model
                .disableCaching();
    }
}
