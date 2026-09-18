package com.github.habench.ui;

/**
 * Holds the standalone monitoring UI started via {@code Habench --serve}.
 */
public final class UIServerHolder {
  private static volatile UIServer server;

  private UIServerHolder() {}

  public static void register(UIServer uiServer) {
    server = uiServer;
  }

  public static UIServer get() {
    return server;
  }

  public static boolean isStandaloneActive() {
    return server != null;
  }
}
