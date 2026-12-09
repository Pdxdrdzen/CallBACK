package db.migration;

import db.migration.V5__normalize_phone_numbers.ContactRow;
import db.migration.V5__normalize_phone_numbers.Plan;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class V5NormalizePhoneNumbersTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID OTHER_USER = UUID.randomUUID();

    private static ContactRow row(UUID user, String phone, String role, long createdAt) {
        return new ContactRow(UUID.randomUUID(), user, phone, role, new Timestamp(createdAt));
    }

    @Test
    void normalizesSingleContact() {
        ContactRow mama = row(USER, "600 200 300", "MEDIUM", 1);

        Plan plan = V5__normalize_phone_numbers.plan(List.of(mama));

        assertEquals(Map.of(mama.id(), "+48600200300"), plan.updates());
        assertTrue(plan.deletes().isEmpty());
    }

    @Test
    void duplicateKeepsTheStrongestRole() {
        ContactRow older = row(USER, "600100300", "LOW", 1);
        ContactRow critical = row(USER, "+48 600 100 300", "CRITICAL", 2);

        Plan plan = V5__normalize_phone_numbers.plan(List.of(older, critical));

        assertEquals(List.of(older.id()), plan.deletes());
        assertEquals(Map.of(critical.id(), "+48600100300"), plan.updates());
    }

    @Test
    void duplicateWithSameRoleKeepsTheOldest() {
        ContactRow older = row(USER, "+48600100300", "HIGH", 1);
        ContactRow newer = row(USER, "600100300", "HIGH", 2);

        Plan plan = V5__normalize_phone_numbers.plan(List.of(newer, older));

        assertEquals(List.of(newer.id()), plan.deletes());
        assertTrue(plan.updates().isEmpty());
    }

    @Test
    void sameNumberOfDifferentUsersIsNotADuplicate() {
        ContactRow mine = row(USER, "600100300", "HIGH", 1);
        ContactRow theirs = row(OTHER_USER, "600100300", "LOW", 1);

        Plan plan = V5__normalize_phone_numbers.plan(List.of(mine, theirs));

        assertTrue(plan.deletes().isEmpty());
        assertEquals(2, plan.updates().size());
    }

    @Test
    void unrecognizedNumberStaysAsIs() {
        ContactRow odd = row(USER, "123", "MEDIUM", 1);

        Plan plan = V5__normalize_phone_numbers.plan(List.of(odd));

        assertTrue(plan.updates().isEmpty());
        assertTrue(plan.deletes().isEmpty());
    }
}