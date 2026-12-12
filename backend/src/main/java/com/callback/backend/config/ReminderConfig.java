package com.callback.backend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Parametry przypomnień i zegar (wstrzykiwany, żeby testy mogły sprawdzać upływ czasu). */
@Configuration
@EnableConfigurationProperties({ReminderProperties.class, MissedCallMergeProperties.class})
public class ReminderConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}