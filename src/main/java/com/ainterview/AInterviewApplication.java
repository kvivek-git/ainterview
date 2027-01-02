package com.ainterview;

import com.ainterview.config.GeminiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(GeminiProperties.class)
public class AInterviewApplication {

	public static void main(String[] args) {
		SpringApplication.run(AInterviewApplication.class, args);
	}
    // testing
}
