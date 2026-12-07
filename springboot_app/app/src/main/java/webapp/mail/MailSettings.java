package webapp.mail;

import java.net.URI;
import java.util.Optional;

import jakarta.mail.internet.InternetAddress;
import org.springframework.core.env.Environment;

/** Reads optional mail settings without allowing binding failures to prevent application startup. */
final class MailSettings {
    final Optional<Transport> transport;
    final Optional<String> passwordResetUrl;

    MailSettings(Environment environment) {
        transport = readTransport(environment);
        passwordResetUrl = readResetUrl(environment);
    }

    static boolean validAddress(String value) {
        try {
            if (value == null || value.isBlank() || value.contains("\r") || value.contains("\n")) {
                return false;
            }
            InternetAddress address = new InternetAddress(value, true);
            address.validate();
            return !address.isGroup() && address.getPersonal() == null && value.equals(address.getAddress())
                    && value.contains("@");
        } catch (Exception exception) {
            return false;
        }
    }

    private static Optional<Transport> readTransport(Environment environment) {
        try {
            String host = required(environment, "spring.mail.host");
            int port = positiveInt(environment, "spring.mail.port");
            String username = required(environment, "spring.mail.username");
            String password = required(environment, "spring.mail.password");
            String from = required(environment, "app.mail.from");
            String protocol = required(environment, "spring.mail.protocol");
            boolean auth = bool(environment, "spring.mail.properties.mail.smtp.auth");
            boolean tls = bool(environment, "spring.mail.properties.mail.smtp.starttls.enable");
            boolean tlsRequired = bool(environment, "spring.mail.properties.mail.smtp.starttls.required");
            boolean testConnection = bool(environment, "spring.mail.test-connection");
            int connectionTimeout = positiveInt(environment, "spring.mail.properties.mail.smtp.connectiontimeout");
            int timeout = positiveInt(environment, "spring.mail.properties.mail.smtp.timeout");
            int writeTimeout = positiveInt(environment, "spring.mail.properties.mail.smtp.writetimeout");
            if (!validHost(host) || port > 65535
                    || !validAddress(username) || !validAddress(from) || !"smtp".equals(protocol)
                    || !auth || !tls || !tlsRequired) {
                return Optional.empty();
            }
            return Optional.of(new Transport(host, port, username, password, from, testConnection,
                    connectionTimeout, timeout, writeTimeout));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    private static Optional<String> readResetUrl(Environment environment) {
        try {
            String value = required(environment, "app.mail.password-reset-url");
            URI uri = URI.create(value);
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null || uri.getRawFragment() != null
                    || uri.getPort() < -1 || uri.getPort() == 0 || uri.getPort() > 65535
                    || (uri.getQuery() != null && uri.getQuery().toLowerCase(java.util.Locale.ROOT)
                            .matches(".*(?:^|&)token(?:=|&|$).*"))) {
                return Optional.empty();
            }
            return Optional.of(value);
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    private static boolean validHost(String host) {
        if (host.length() > 253) {
            return false;
        }
        for (String label : host.split("\\.", -1)) {
            if (!label.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) {
                return false;
            }
        }
        return true;
    }

    private static String required(Environment environment, String name) {
        String value = environment.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing optional mail setting");
        }
        return value;
    }

    private static int positiveInt(Environment environment, String name) {
        int value = Integer.parseInt(required(environment, name));
        if (value <= 0) {
            throw new IllegalArgumentException("Invalid optional mail number");
        }
        return value;
    }

    private static boolean bool(Environment environment, String name) {
        String value = required(environment, name);
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("Invalid optional mail boolean");
        }
        return Boolean.parseBoolean(value);
    }

    // Deliberately not a record: diagnostics must not print credentials.
    static final class Transport {
        final String host;
        final int port;
        final String username;
        final String password;
        final String from;
        final boolean testConnection;
        final int connectionTimeout;
        final int timeout;
        final int writeTimeout;

        Transport(String host, int port, String username, String password, String from,
                boolean testConnection, int connectionTimeout, int timeout, int writeTimeout) {
            this.host = host;
            this.port = port;
            this.username = username;
            this.password = password;
            this.from = from;
            this.testConnection = testConnection;
            this.connectionTimeout = connectionTimeout;
            this.timeout = timeout;
            this.writeTimeout = writeTimeout;
        }
    }
}
