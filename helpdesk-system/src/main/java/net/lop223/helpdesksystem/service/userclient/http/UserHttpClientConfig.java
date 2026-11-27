package net.lop223.helpdesksystem.service.userclient.http;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration
@ConditionalOnProperty(prefix = "services.user", name = "transport", havingValue = "http")
@EnableConfigurationProperties(UserHttpClientProperties.class)
public class UserHttpClientConfig {

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    @Bean
    public UserHttpExchangeClient userHttpExchangeClient(
            RestClient.Builder restClientBuilder,
            UserHttpClientProperties httpProperties,
            @Value("${services.user.base-url}") String baseUrl,
            @Value("${services.user.api-token:}") String apiToken
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(httpProperties.connectTimeout());
        requestFactory.setReadTimeout(httpProperties.readTimeout());

        RestClient restClient = restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(INTERNAL_TOKEN_HEADER, apiToken)
                .build();

        HttpServiceProxyFactory factory = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build();

        return factory.createClient(UserHttpExchangeClient.class);
    }

    @Bean
    public HttpUserLookupAdapter httpUserLookupAdapter(UserHttpExchangeClient client) {
        return new HttpUserLookupAdapter(client);
    }
}