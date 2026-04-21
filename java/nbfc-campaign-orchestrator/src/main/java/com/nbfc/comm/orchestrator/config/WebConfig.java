package com.nbfc.comm.orchestrator.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web configuration for global Cross-Origin Resource Sharing (CORS).
 * 
 * <p>Enables the Flutter frontend (running in Browser, Emulator, or Simulator)
 * to communicate with this backend without origin-related blocks.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("*") // Set to specific origins in production
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")
                .allowedHeaders("*")
                .maxAge(3600);
        
        // Log CORS enablement for dev visibility
        System.out.println("[CONFIG] Global CORS enabled for all origins (Dev Mode)");
    }
}
