package net.lop223.userservice.grpc;

import net.lop223.userservice.security.InternalApiTokenValidator;
import net.lop223.userservice.service.AppUserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GrpcServerConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    PropertiesConfiguration.class,
                    UserGrpcService.class,
                    InternalTokenGrpcInterceptor.class,
                    UserGrpcServerLifecycle.class
            )
            .withBean(AppUserService.class, () -> mock(AppUserService.class))
            .withBean(InternalApiTokenValidator.class, () -> new InternalApiTokenValidator("test-token"));

    @Test
    @DisplayName("gRPC-сервер вимкнений за замовчуванням, коли grpc.server.enabled не задано")
    void disabledByDefault_doesNotCreateLifecycleBean() {
        contextRunner
                .withPropertyValues("grpc.server.port=0")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(UserGrpcServerLifecycle.class);
                });
    }

    @Test
    @DisplayName("gRPC-сервер стартує та зупиняється разом із контекстом, коли grpc.server.enabled=true")
    void enabledTrue_startsAndStopsWithContext() {
        final UserGrpcServerLifecycle[] lifecycleHolder = new UserGrpcServerLifecycle[1];

        contextRunner
                .withPropertyValues("grpc.server.enabled=true", "grpc.server.port=0")
                .run(context -> {
                    assertThat(context).hasSingleBean(UserGrpcServerLifecycle.class);
                    UserGrpcServerLifecycle lifecycle = context.getBean(UserGrpcServerLifecycle.class);
                    lifecycleHolder[0] = lifecycle;
                    assertThat(lifecycle.isRunning()).isTrue();
                });

        assertThat(lifecycleHolder[0].isRunning()).isFalse();
    }

    @Configuration
    @EnableConfigurationProperties(GrpcServerProperties.class)
    static class PropertiesConfiguration {
    }
}