package net.lop223.helpdesksystem.service.userclient;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "services.user")
public record UserClientTransportProperties(UserClientTransport transport) {

    public UserClientTransportProperties {
        if (transport == null) {
            throw new IllegalArgumentException(
                    "Property 'services.user.transport' must be explicitly set to 'http' or 'grpc'"
            );
        }
    }

    public enum UserClientTransport {
        HTTP,
        GRPC
    }
}