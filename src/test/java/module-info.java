// SPDX-License-Identifier: Apache-2.0
module com.guicedee.vertx.web.test {
    requires com.guicedee.vertx.web;
    requires com.guicedee.guicedinjection;
    requires org.junit.jupiter.api;
    requires java.net.http;

    uses com.guicedee.vertx.spi.VerticleStartup;

    opens com.guicedee.vertx.web.test to
            com.google.guice,
            org.junit.platform.commons;

    provides com.guicedee.vertx.web.spi.VertxRouterConfigurator with
            com.guicedee.vertx.web.test.WebResetTest.Routes,
            com.guicedee.vertx.web.test.WebConfigurationResetTest.Gate,
            com.guicedee.vertx.web.test.VertxWebVerticleStartupTest.Routes;

    provides com.guicedee.vertx.web.spi.VertxHttpServerConfigurator with
            com.guicedee.vertx.web.test.WebTlsResetTest.CaptureListener;
}
