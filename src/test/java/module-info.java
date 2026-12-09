module com.guicedee.vertx.web.test {
    requires com.guicedee.vertx.web;
    requires com.guicedee.guicedinjection;
    requires org.junit.jupiter.api;
    requires java.net.http;

    opens com.guicedee.vertx.web.test to
            com.google.guice,
            org.junit.platform.commons;

    provides com.guicedee.vertx.web.spi.VertxRouterConfigurator with
            com.guicedee.vertx.web.test.WebResetTest.Routes,
            com.guicedee.vertx.web.test.WebConfigurationResetTest.Gate;
}
