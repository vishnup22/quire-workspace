package com.quire.config;

import com.quire.realtime.DocWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final DocWebSocketHandler docWebSocketHandler;
    private final String allowedOrigins;

    public WebSocketConfig(
            DocWebSocketHandler docWebSocketHandler,
            @org.springframework.beans.factory.annotation.Value("${quire.cors.allowed-origins}") String allowedOrigins) {
        this.docWebSocketHandler = docWebSocketHandler;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(docWebSocketHandler, "/ws/docs")
                .setAllowedOrigins(allowedOrigins.split(","));
    }
}
