package dev.factoids.snail;

import java.lang.invoke.MethodHandles;
import java.lang.management.ManagementFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

public final class Main {

  private static final Logger logger =
      LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

  private Main() {}

  static void main(String[] args) {
    SLF4JBridgeHandler.removeHandlersForRootLogger();
    SLF4JBridgeHandler.install();
    io.helidon.microprofile.cdi.Main.main(args);
    logger.info("app started in {}ms", ManagementFactory.getRuntimeMXBean().getUptime());
  }
}
