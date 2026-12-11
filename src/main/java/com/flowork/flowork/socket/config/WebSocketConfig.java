package com.flowork.flowork.socket.config;

import com.flowork.flowork.common.config.CorsProperties;
import com.flowork.flowork.security.StompChannelInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig  implements WebSocketMessageBrokerConfigurer {
    private final StompChannelInterceptor stompChannelInterceptor;
    private final CorsProperties corsProperties;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry){
        registry.addEndpoint("/ws")
                // REST(CORS)와 같은 허용 목록. 같은 출처(nginx 프록시)는 목록과 상관없이 허용된다
                .setAllowedOrigins(corsProperties.allowedOrigins().toArray(String[]::new))
                .withSockJS();

    }
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry){
        registry.enableSimpleBroker("/topic","/queue"); // subscribe prefix
        registry.setApplicationDestinationPrefixes("/pub");//publish prefix
    }
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration){
        registration.interceptors(stompChannelInterceptor);
    }
}
