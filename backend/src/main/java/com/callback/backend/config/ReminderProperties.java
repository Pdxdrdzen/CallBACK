package com.callback.backend.config;

import com.callback.backend.domain.model.PriorityLevel;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Optional;

/**
 * Rytm i limity przypomnień (READAI §8.1, §8.5). Wartości robocze, do zmiany bez zmiany kodu,
 * np. {@code callback.reminders.critical-interval=3m}.
 *
 * @param criticalInterval   co ile przypominać o CRITICAL (domyślnie 5 min)
 * @param highInterval       co ile przypominać o HIGH (domyślnie 30 min)
 * @param criticalMaxAge     po jakim czasie od pierwszego zdarzenia CRITICAL przestać; brak = bez limitu
 * @param highMaxAge         po jakim czasie od pierwszego zdarzenia HIGH przestać (domyślnie 12 h)
 * @param batchSize          ile przypomnień monitor obsługuje w jednym przebiegu
 */
@ConfigurationProperties(prefix = "callback.reminders")
public record ReminderProperties(Duration criticalInterval, Duration highInterval,
                                 Duration criticalMaxAge, Duration highMaxAge, Integer batchSize) {

    public ReminderProperties {
        criticalInterval = criticalInterval == null ? Duration.ofMinutes(5) : criticalInterval;
        highInterval = highInterval == null ? Duration.ofMinutes(30) : highInterval;
        highMaxAge = highMaxAge == null ? Duration.ofHours(12) : highMaxAge;
        batchSize = batchSize == null ? 100 : batchSize;
    }

    public static ReminderProperties defaults() {
        return new ReminderProperties(null, null, null, null, null);
    }

    public Duration intervalFor(PriorityLevel level) {
        return level == PriorityLevel.CRITICAL ? criticalInterval : highInterval;
    }

    public Optional<Duration> maxAgeFor(PriorityLevel level) {
        return Optional.ofNullable(level == PriorityLevel.CRITICAL ? criticalMaxAge : highMaxAge);
    }
}