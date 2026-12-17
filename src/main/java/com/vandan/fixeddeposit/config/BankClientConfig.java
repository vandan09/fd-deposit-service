package com.vandan.fixeddeposit.config;

import java.net.http.HttpClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class BankClientConfig {

    @Bean
    RestClient bankRestClient(RestClient.Builder builder, BankProperties bank) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(bank.readTimeout());

        return builder
                .baseUrl(bank.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
