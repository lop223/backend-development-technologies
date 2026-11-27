package net.lop223.helpdesksystem.service.userclient;

import net.lop223.helpdesksystem.service.userclient.grpc.GrpcUserLookupAdapter;
import net.lop223.helpdesksystem.service.userclient.grpc.UserGrpcClientConfig;
import net.lop223.helpdesksystem.service.userclient.http.HttpUserLookupAdapter;
import net.lop223.helpdesksystem.service.userclient.http.UserHttpClientConfig;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class UserClientConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    UserClientTransportConfig.class,
                    UserHttpClientConfig.class,
                    UserGrpcClientConfig.class
            )
            .withBean(RestClient.Builder.class, RestClient::builder)
            .withPropertyValues(
                    "services.user.base-url=http://localhost:8082",
                    "services.user.api-token=test-token",
                    "services.user.http.connect-timeout=2s",
                    "services.user.http.read-timeout=4s",
                    "services.user.grpc.host=localhost",
                    "services.user.grpc.port=9092",
                    "services.user.grpc.deadline=3s"
            );

    @Test
    @DisplayName("При transport=http активується лише HttpUserLookupAdapter для всіх трьох портів")
    void httpTransport_registersHttpAdapterOnly() {
        contextRunner
                .withPropertyValues("services.user.transport=http")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(HttpUserLookupAdapter.class);
                    assertThat(context).doesNotHaveBean(GrpcUserLookupAdapter.class);
                    assertThat(context.getBean(UserByIdLookup.class)).isInstanceOf(HttpUserLookupAdapter.class);
                    assertThat(context.getBean(UserByUsernameLookup.class)).isInstanceOf(HttpUserLookupAdapter.class);
                    assertThat(context.getBean(UsersDirectoryLookup.class)).isInstanceOf(HttpUserLookupAdapter.class);
                });
    }

    @Test
    @DisplayName("При transport=grpc активується лише GrpcUserLookupAdapter для всіх трьох портів")
    void grpcTransport_registersGrpcAdapterOnly() {
        contextRunner
                .withPropertyValues("services.user.transport=grpc")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GrpcUserLookupAdapter.class);
                    assertThat(context).doesNotHaveBean(HttpUserLookupAdapter.class);
                    assertThat(context.getBean(UserByIdLookup.class)).isInstanceOf(GrpcUserLookupAdapter.class);
                    assertThat(context.getBean(UserByUsernameLookup.class)).isInstanceOf(GrpcUserLookupAdapter.class);
                    assertThat(context.getBean(UsersDirectoryLookup.class)).isInstanceOf(GrpcUserLookupAdapter.class);
                });
    }

    @Test
    @DisplayName("Невідоме значення services.user.transport призводить до падіння запуску (fail-fast)")
    void unknownTransport_failsStartup() {
        contextRunner
                .withPropertyValues("services.user.transport=soap")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("Порожнє значення services.user.transport призводить до падіння запуску (fail-fast)")
    void emptyTransport_failsStartup() {
        contextRunner
                .withPropertyValues("services.user.transport=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("Некоректний HTTP connect-timeout призводить до падіння запуску")
    void invalidHttpTimeout_failsStartup() {
        contextRunner
                .withPropertyValues(
                        "services.user.transport=http",
                        "services.user.http.connect-timeout=0s"
                )
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("Некоректний gRPC deadline призводить до падіння запуску")
    void invalidGrpcDeadline_failsStartup() {
        contextRunner
                .withPropertyValues(
                        "services.user.transport=grpc",
                        "services.user.grpc.deadline=-1s"
                )
                .run(context -> assertThat(context).hasFailed());
    }
}