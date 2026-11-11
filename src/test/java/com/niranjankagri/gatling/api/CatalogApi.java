package com.niranjankagri.gatling.api;

import io.gatling.javaapi.core.ChainBuilder;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jmesPath;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/** {@code GET /products}. */
public final class CatalogApi {

    private CatalogApi() {
    }

    /**
     * Lists the products, checks the list is not empty, and picks one of them as {@code sku} for the order. Taking
     * the SKU from the response (not a hard-coded list) keeps the test working when the catalogue changes.
     */
    public static ChainBuilder browseAndPickProduct() {
        return exec(http("List products")
                .get("/products")
                .check(status().is(200))
                .check(jmesPath("[*].sku").ofList().saveAs("skus")))
                .exec(session -> {
                    List<String> skus = session.getList("skus");
                    return session.set("sku", skus.get(ThreadLocalRandom.current().nextInt(skus.size())));
                });
    }
}
