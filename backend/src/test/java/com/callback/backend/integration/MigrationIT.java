package com.callback.backend.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Migracje Flyway na prawdziwym PostgreSQL, z danymi zapisanymi w najstarszej wersji schematu (V1). */
@Tag("integration")
@Testcontainers
class MigrationIT {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(TestInfrastructure.POSTGRES_IMAGE);

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        flyway(null).clean();
    }

    @Test
    void allMigrationsApplyToEmptyDatabase() {
        Flyway flyway = flyway(null);

        assertThat(flyway.migrate().success).isTrue();

        assertThat(flyway.info().pending()).isEmpty();
        flyway.validate();
    }

    @Test
    void dataFromFirstVersionSurvivesUpgrade() {
        flyway("1").migrate();
        UUID user = jdbc.queryForObject("insert into users (email, password_hash, role) "
                + "values ('Jan@Test.PL', 'x', 'STANDARD') returning id", UUID.class);
        jdbc.update("insert into contacts (user_id, name, phone_number, priority_role) values (?, 'Mama', '600 200 300', 'FAMILY')", user);
        jdbc.update("insert into emergency_keywords (user_id, keyword, weight) values (?, 'pomocy', 5)", user);

        flyway(null).migrate();

        assertThat(jdbc.queryForObject("select email from users where id = ?", String.class, user)).isEqualTo("jan@test.pl");
        assertThat(jdbc.queryForObject("select first_name from users where id = ?", String.class, user)).isNull();
        assertThat(jdbc.queryForObject("select phone_number from contacts where user_id = ?", String.class, user))
                .isEqualTo("+48600200300");
        assertThat(jdbc.queryForObject("select weight from emergency_keywords where user_id = ?", Integer.class, user))
                .isEqualTo(55);
        assertThat(jdbc.queryForObject("select priority_role from contacts where user_id = ?", String.class, user))
                .isEqualTo("HIGH");
    }

    private Flyway flyway(String target) {
        var configuration = Flyway.configure().dataSource(dataSource).cleanDisabled(false);
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }
}
