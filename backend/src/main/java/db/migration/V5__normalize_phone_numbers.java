package db.migration;

import com.callback.backend.common.phone.PhoneNumbers;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * P0-5: numery w {@code users} i {@code contacts} sprowadzone do E.164 tą samą funkcją,
 * której używa aplikacja ({@link PhoneNumbers}). Migracja jest w Javie, bo w SQL nie da się
 * rzetelnie rozpoznać formatów numerów.
 *
 * <p>Po normalizacji dwa kontakty jednego użytkownika mogą mieć ten sam numer
 * („600100200” i „+48 600 100 200”). Zostaje ten z najmocniejszą rolą, przy remisie
 * najstarszy; pozostałe są usuwane (nic nie wskazuje na kontakty kluczem obcym).
 * Numery, których nie da się rozpoznać, zostają bez zmian.
 * Ograniczenie UNIQUE dodaje następna migracja (V6).
 */
public class V5__normalize_phone_numbers extends BaseJavaMigration {

    private static final List<String> ROLE_ORDER = List.of("NONE", "LOW", "MEDIUM", "HIGH", "CRITICAL");

    record ContactRow(UUID id, UUID userId, String phoneNumber, String role, Timestamp createdAt) {
    }

    record Plan(Map<UUID, String> updates, List<UUID> deletes) {
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        normalizeUsers(connection);

        Plan plan = plan(readContacts(connection));
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM contacts WHERE id = ?")) {
            for (UUID id : plan.deletes()) {
                delete.setObject(1, id);
                delete.addBatch();
            }
            delete.executeBatch();
        }
        try (PreparedStatement update = connection.prepareStatement("UPDATE contacts SET phone_number = ? WHERE id = ?")) {
            for (Map.Entry<UUID, String> entry : plan.updates().entrySet()) {
                update.setString(1, entry.getValue());
                update.setObject(2, entry.getKey());
                update.addBatch();
            }
            update.executeBatch();
        }
    }

    static Plan plan(List<ContactRow> rows) {
        Map<String, List<ContactRow>> groups = new LinkedHashMap<>();
        Map<UUID, String> normalized = new LinkedHashMap<>();
        for (ContactRow row : rows) {
            String number = PhoneNumbers.toE164(row.phoneNumber()).orElse(row.phoneNumber());
            normalized.put(row.id(), number);
            groups.computeIfAbsent(row.userId() + "|" + number, key -> new ArrayList<>()).add(row);
        }

        Comparator<ContactRow> keepFirst = Comparator
                .comparingInt((ContactRow row) -> ROLE_ORDER.indexOf(row.role())).reversed()
                .thenComparing(ContactRow::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));

        Map<UUID, String> updates = new LinkedHashMap<>();
        List<UUID> deletes = new ArrayList<>();
        for (List<ContactRow> group : groups.values()) {
            group.sort(keepFirst);
            ContactRow kept = group.get(0);
            String number = normalized.get(kept.id());
            if (!number.equals(kept.phoneNumber())) {
                updates.put(kept.id(), number);
            }
            group.stream().skip(1).map(ContactRow::id).forEach(deletes::add);
        }
        return new Plan(updates, deletes);
    }

    private static void normalizeUsers(Connection connection) throws SQLException {
        Map<UUID, String> updates = new LinkedHashMap<>();
        try (Statement select = connection.createStatement();
             ResultSet rs = select.executeQuery("SELECT id, phone_number FROM users WHERE phone_number IS NOT NULL")) {
            while (rs.next()) {
                String raw = rs.getString("phone_number");
                String number = PhoneNumbers.toE164(raw).orElse(raw);
                if (!number.equals(raw)) {
                    updates.put(rs.getObject("id", UUID.class), number);
                }
            }
        }
        try (PreparedStatement update = connection.prepareStatement("UPDATE users SET phone_number = ? WHERE id = ?")) {
            for (Map.Entry<UUID, String> entry : updates.entrySet()) {
                update.setString(1, entry.getValue());
                update.setObject(2, entry.getKey());
                update.addBatch();
            }
            update.executeBatch();
        }
    }

    private static List<ContactRow> readContacts(Connection connection) throws SQLException {
        List<ContactRow> rows = new ArrayList<>();
        try (Statement select = connection.createStatement();
             ResultSet rs = select.executeQuery(
                     "SELECT id, user_id, phone_number, priority_role, created_at FROM contacts")) {
            while (rs.next()) {
                rows.add(new ContactRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("phone_number"),
                        rs.getString("priority_role"),
                        rs.getTimestamp("created_at")));
            }
        }
        return rows;
    }
}