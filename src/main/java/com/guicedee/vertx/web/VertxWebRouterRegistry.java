// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web;

import io.vertx.ext.web.Router;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry for sub-routers contributed by Verticles.
 */
public class VertxWebRouterRegistry {
    private static final List<Router> subRouters = Collections.synchronizedList(new ArrayList<>());

    private VertxWebRouterRegistry() {
    }

    public static void addRouter(Router router) {
        subRouters.add(router);
    }

    /** Drops every sub-router; they belong to the Vert.x instance and injector that created them. */
    public static void clear() {
        subRouters.clear();
    }

    public static List<Router> getSubRouters() {
        return new ArrayList<>(subRouters);
    }
}
