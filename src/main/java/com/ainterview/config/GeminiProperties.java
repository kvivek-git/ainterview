package com.ainterview.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gemini")
public record GeminiProperties(
        String model,
        String promptVersion,
        int timeoutMs
) {
}
