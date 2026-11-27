package net.lop223.helpdesksystem.service.userclient.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "services.user.grpc")
public record UserGrpcClientProperties(
        String host,
        int port,
        Duration deadline
) {
    public UserGrpcClientProperties {
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("services.user.grpc.host must not be blank");
        }
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("services.user.grpc.port must be between 1 and 65535");
        }
        if (deadline == null || deadline.isNegative() || deadline.isZero()) {
            throw new IllegalArgumentException("services.user.grpc.deadline must be a positive duration");
        }
    }
}