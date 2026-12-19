// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.spi;

import java.util.List;

/** Supplies extra isolated listeners to the Guiced startup/shutdown lifecycle. */
public interface ManagedHttpListenerProvider {
    List<ManagedHttpListener> listeners();
}
