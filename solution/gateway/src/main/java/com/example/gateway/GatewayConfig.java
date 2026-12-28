package com.example.gateway;

import java.nio.charset.StandardCharsets;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import reactor.core.publisher.Mono;

@Configuration
public class GatewayConfig {

    @Bean
    public GlobalFilter tokenFilter() {
        return (exchange, chain) -> {
            String path = exchange.getRequest().getPath().value();
            if (!path.startsWith("/api/")) {
                return chain.filter(exchange);
            }
            String auth = exchange.getRequest().getHeaders().getFirst("Authorization");
            String clientType = exchange.getRequest().getHeaders().getFirst("X-Client-Type");
            boolean valid = false;
            if ("Bearer desktop-token".equals(auth)) {
                valid = clientType == null || "DESKTOP".equalsIgnoreCase(clientType);
            } else if ("Bearer mobile-token".equals(auth)) {
                valid = clientType == null || "MOBILE".equalsIgnoreCase(clientType);
            }
            if (!valid) {
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
                byte[] body = ("{\"code\":\"UNAUTHORIZED\","
                        + "\"message\":\"missing or invalid token for client type\"}")
                        .getBytes(StandardCharsets.UTF_8);
                DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(body);
                return exchange.getResponse().writeWith(Mono.just(buffer));
            }
            return chain.filter(exchange);
        };
    }
}
