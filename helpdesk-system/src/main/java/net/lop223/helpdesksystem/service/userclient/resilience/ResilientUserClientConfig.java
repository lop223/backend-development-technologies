package net.lop223.helpdesksystem.service.userclient.resilience;

import net.lop223.helpdesksystem.service.userclient.grpc.GrpcUserLookupAdapter;
import net.lop223.helpdesksystem.service.userclient.http.HttpUserLookupAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class ResilientUserClientConfig {

    @Bean
    @Primary
    public ResilientUserLookupDecorator resilientUserLookupDecorator(
            ObjectProvider<HttpUserLookupAdapter> httpAdapterProvider,
            ObjectProvider<GrpcUserLookupAdapter> grpcAdapterProvider
    ) {
        HttpUserLookupAdapter httpAdapter = httpAdapterProvider.getIfAvailable();
        if (httpAdapter != null) {
            return new ResilientUserLookupDecorator(httpAdapter, httpAdapter, httpAdapter);
        }

        GrpcUserLookupAdapter grpcAdapter = grpcAdapterProvider.getIfAvailable();
        if (grpcAdapter != null) {
            return new ResilientUserLookupDecorator(grpcAdapter, grpcAdapter, grpcAdapter);
        }

        throw new IllegalStateException(
                "No UserLookup transport adapter bean (HTTP or gRPC) is configured"
        );
    }
}