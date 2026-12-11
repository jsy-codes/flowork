package com.flowork.flowork.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * REST(CORS)와 WebSocket이 같은 허용 출처 목록을 쓴다.
 * 운영은 nginx가 같은 출처로 프록시하므로 비워 둬도 되고, 다른 도메인에서 호출할 때만 추가한다.
 */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(List<String> allowedOrigins) {
    public CorsProperties {
        allowedOrigins = (allowedOrigins == null) ? List.of() : List.copyOf(allowedOrigins);
    }
}
