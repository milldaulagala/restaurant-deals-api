package com.mill.restaurantdeals.infrastructure.feed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mill.restaurantdeals.application.feed.RestaurantFeed;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
class RestaurantFeedConfiguration {
    @Bean
    RestaurantFeed restaurantFeed(
            RestClient.Builder builder,
            ObjectMapper objectMapper,
            @Value("${restaurant-feed.url}") URI feedUrl,
            @Value("${restaurant-feed.connect-timeout}") Duration connectTimeout,
            @Value("${restaurant-feed.read-timeout}") Duration readTimeout) {

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);

        return new RestClientRestaurantFeed(
                builder.requestFactory(requestFactory).build(), feedUrl, objectMapper);
    }
}
