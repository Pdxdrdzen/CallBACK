package com.callback.backend.config;

import com.callback.backend.domain.model.PriorityRole;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.EnumMap;
import java.util.Map;

/**
 * Punkty za rolę kontaktu (READAI §7.2). Wartości domyślne są w kodzie; każdą można nadpisać
 * w konfiguracji, np. {@code callback.priority.role-points.MEDIUM=30}.
 *
 * @param rolePoints          punkty dla każdej roli; brakujące role dostają wartość domyślną
 * @param unknownSenderPoints punkty dla numeru spoza kontaktów
 */
@ConfigurationProperties(prefix = "callback.priority")
public record PriorityScoringProperties(Map<PriorityRole, Integer> rolePoints, Integer unknownSenderPoints) {

    static final Map<PriorityRole, Integer> DEFAULT_ROLE_POINTS = Map.of(
            PriorityRole.NONE, 0,
            PriorityRole.LOW, 10,
            PriorityRole.MEDIUM, 25,
            PriorityRole.HIGH, 50,
            PriorityRole.CRITICAL, 80);

    static final int DEFAULT_UNKNOWN_SENDER_POINTS = 0;

    public PriorityScoringProperties {
        Map<PriorityRole, Integer> merged = new EnumMap<>(DEFAULT_ROLE_POINTS);
        if (rolePoints != null) {
            merged.putAll(rolePoints);
        }
        rolePoints = Map.copyOf(merged);
        if (unknownSenderPoints == null) {
            unknownSenderPoints = DEFAULT_UNKNOWN_SENDER_POINTS;
        }
    }

    /** Konfiguracja z samymi wartościami domyślnymi. */
    public static PriorityScoringProperties defaults() {
        return new PriorityScoringProperties(null, null);
    }

    public int pointsFor(PriorityRole role) {
        return rolePoints.get(role);
    }
}
