package com.github.habench.util;

/**
 * Verifies that the runtime classpath includes a complete habench build.
 */
public final class ClasspathVerifier {
  private static final String[] REQUIRED = {
      "com.github.habench.control.ha.RecoveryResult",
      "com.github.habench.control.ha.RecoveryDetector",
      "com.github.habench.control.orchestrator.ExperimentOrchestrator",
      "com.github.habench.report.ExperimentReportWriter",
  };

  private ClasspathVerifier() {}

  public static void verifyHaClasses() {
    for (String className : REQUIRED) {
      try {
        Class.forName(className);
      } catch (ClassNotFoundException e) {
        throw new IllegalStateException(
            "Missing class " + className + " on classpath. "
                + "Run 'mvn clean package -DskipTests' from the project root, "
                + "then restart ./runUIServer.sh (UI JVM must be restarted after rebuild).",
            e);
      }
    }
  }
}
