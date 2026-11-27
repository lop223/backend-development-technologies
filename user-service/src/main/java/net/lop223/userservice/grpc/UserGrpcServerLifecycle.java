package net.lop223.userservice.grpc;

import io.grpc.Grpc;
import io.grpc.InsecureServerCredentials;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(prefix = "grpc.server", name = "enabled", havingValue = "true")
public class UserGrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(UserGrpcServerLifecycle.class);

    private final GrpcServerProperties properties;
    private final UserGrpcService userGrpcService;
    private final InternalTokenGrpcInterceptor tokenInterceptor;

    private Server server;
    private volatile boolean running;

    public UserGrpcServerLifecycle(
            GrpcServerProperties properties,
            UserGrpcService userGrpcService,
            InternalTokenGrpcInterceptor tokenInterceptor
    ) {
        this.properties = properties;
        this.userGrpcService = userGrpcService;
        this.tokenInterceptor = tokenInterceptor;
    }

    @Override
    public void start() {
        if (running) {
            return;
        }
        try {
            server = Grpc.newServerBuilderForPort(
                            properties.port(),
                            InsecureServerCredentials.create()
                    )
                    .addService(ServerInterceptors.intercept(userGrpcService, tokenInterceptor))
                    .build()
                    .start();
            running = true;
            log.info("user-service gRPC server started on port {}", server.getPort());
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Failed to start gRPC server on port " + properties.port(),
                    ex
            );
        }
    }

    @Override
    public void stop() {
        if (!running || server == null) {
            return;
        }
        log.info("Stopping user-service gRPC server...");
        server.shutdown();
        try {
            if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                server.shutdownNow();
                server.awaitTermination(5, TimeUnit.SECONDS);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            server.shutdownNow();
        } finally {
            running = false;
            log.info("user-service gRPC server stopped");
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}