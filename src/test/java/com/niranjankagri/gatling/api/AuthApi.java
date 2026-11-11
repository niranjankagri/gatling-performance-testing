package com.niranjankagri.gatling.api;

import io.gatling.javaapi.core.ChainBuilder;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jmesPath;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * {@code POST /login}. Endpoint objects like this one are the load-test version of page objects: the request, its
 * checks and what it saves for later steps live in one place, and journeys only chain them.
 */
public final class AuthApi {

    private AuthApi() {
    }

    /** Logs in as the customer from the feeder ({@code #{email}}, {@code #{password}}) and saves {@code token}. */
    public static ChainBuilder logIn() {
        return exec(http("Log in")
                .post("/login")
                .body(StringBody("{\"email\":\"#{email}\",\"password\":\"#{password}\"}"))
                .check(status().is(200))
                // Correlation: later requests send this token, so a missing token fails here, not three steps later
                .check(jmesPath("token").saveAs("token")));
    }
}
