// SPDX-License-Identifier: Apache-2.0
import com.guicedee.client.services.lifecycle.IGuicePostStartup;
import com.guicedee.vertx.web.VertxWebServerPostStartup;

module com.guicedee.vertx.web {
    uses com.guicedee.vertx.web.spi.VertxRouterConfigurator;
    uses com.guicedee.vertx.web.spi.VertxHttpServerConfigurator;
    uses com.guicedee.vertx.web.spi.VertxHttpServerOptionsConfigurator;
    uses com.guicedee.vertx.web.spi.ManagedHttpListenerProvider;

    exports com.guicedee.vertx.web.spi;

    requires transitive com.guicedee.vertx;
    requires transitive io.vertx.web;
    requires transitive io.vertx.core;
    requires io.netty.handler;
    requires io.netty.codec.compression;
    requires static lombok;

    provides IGuicePostStartup with
            VertxWebServerPostStartup,
            com.guicedee.vertx.web.ManagedHttpListenersLifecycle;
    provides com.guicedee.client.services.lifecycle.IGuicePreDestroy with
            com.guicedee.vertx.web.ManagedHttpListenersLifecycle;

    provides com.guicedee.vertx.spi.VerticleStartup with
            com.guicedee.vertx.web.VertxWebVerticleStartup;

    opens com.guicedee.vertx.web to
            com.google.guice;
}
