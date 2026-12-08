package dev.ioza.kingdom.bastion.configuration;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.time.Duration;

@Configuration
@EnableScheduling
public class GatewayConfiguration {

    @Bean
    HttpClientCustomizer kingdomDnsResolver() {
        return client -> client.resolver(spec -> spec.cacheMinTimeToLive(Duration.ZERO)
                .cacheMaxTimeToLive(Duration.ofSeconds(5)).cacheNegativeTimeToLive(Duration.ZERO));
    }


    @Bean
    RouteLocator kingdomRoute(RouteLocatorBuilder builder) {

        return builder.routes().build();
    }

}
