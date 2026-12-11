package com.wattwise.config;

/**
 * Holds HTTP server runtime configuration loaded from environment variables.
 */
public record ServerConfig(String host, int port) {

    public static final String DEFAULT_HOST = "0.0.0.0";
    public static final int DEFAULT_PORT = 8080;

    /**
     * Loads server configuration, reading {@code PORT} from the environment and
     * defaulting to {@value #DEFAULT_PORT} when unset or blank.
     *
     * @return resolved {@link ServerConfig} bound to {@code 0.0.0.0}
     */
    public static ServerConfig fromEnvironment() {
        String rawPort = System.getenv("PORT");
        int port = DEFAULT_PORT;

        if (rawPort != null && !rawPort.isBlank()) {
            try {
                int parsed = Integer.parseInt(rawPort.trim());
                if (parsed < 1 || parsed > 65535) {
                    throw new IllegalArgumentException(
                            "PORT must be between 1 and 65535, got: " + parsed);
                }
                port = parsed;
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(
                        "Invalid PORT environment variable: '" + rawPort + "'", ex);
            }
        }

        return new ServerConfig(DEFAULT_HOST, port);
    }
}
