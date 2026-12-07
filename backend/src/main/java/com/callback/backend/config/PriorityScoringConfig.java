package com.callback.backend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Rejestruje parametry punktacji priorytetów ({@link PriorityScoringProperties}). */
@Configuration
@EnableConfigurationProperties(PriorityScoringProperties.class)
public class PriorityScoringConfig {
}
