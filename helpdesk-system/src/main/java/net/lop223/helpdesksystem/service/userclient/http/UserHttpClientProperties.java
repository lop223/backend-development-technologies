package net.lop223.helpdesksystem.service.userclient.http;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "services.user.http")
public record UserHttpClientProperties(
        Duration connectTimeout,
        Duration readTimeout
) {
    public UserHttpClientProperties {
        if (connectTimeout == null || connectTimeout.isNegative() || connectTimeout.isZero()) {
            throw new IllegalArgumentException(
                    "services.user.http.connect-timeout must be a positive duration"
            );
        }
        if (readTimeout == null || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException(
                    "services.user.http.read-timeout must be a positive duration"
            );
        }
    }
}