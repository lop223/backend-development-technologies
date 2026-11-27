package net.lop223.helpdesksystem.service.userclient.grpc;

import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import net.lop223.usercontract.grpc.UserLookupGrpcServiceGrpc;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "services.user", name = "transport", havingValue = "grpc")
@EnableConfigurationProperties(UserGrpcClientProperties.class)
public class UserGrpcClientConfig {

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    @Bean(destroyMethod = "shutdownNow")
    public ManagedChannel userServiceGrpcChannel(UserGrpcClientProperties grpcProperties) {
        return Grpc.newChannelBuilderForAddress(
                        grpcProperties.host(),
                        grpcProperties.port(),
                        InsecureChannelCredentials.create()
                )
                .build();
    }

    @Bean
    public UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub userLookupBlockingStub(
            ManagedChannel userServiceGrpcChannel,
            @Value("${services.user.api-token:}") String apiToken
    ) {
        Metadata headers = new Metadata();
        headers.put(
                Metadata.Key.of(INTERNAL_TOKEN_HEADER, Metadata.ASCII_STRING_MARSHALLER),
                apiToken
        );

        return UserLookupGrpcServiceGrpc.newBlockingStub(userServiceGrpcChannel)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    @Bean
    public GrpcUserLookupAdapter grpcUserLookupAdapter(
            UserLookupGrpcServiceGrpc.UserLookupGrpcServiceBlockingStub userLookupBlockingStub,
            UserGrpcClientProperties grpcProperties
    ) {
        return new GrpcUserLookupAdapter(userLookupBlockingStub, grpcProperties.deadline());
    }
}