package net.lop223.userservice.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "grpc.server")
public record GrpcServerProperties(
        boolean enabled,
        int port
) {
    public GrpcServerProperties {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("grpc.server.port must be between 0 and 65535");
        }
    }
}