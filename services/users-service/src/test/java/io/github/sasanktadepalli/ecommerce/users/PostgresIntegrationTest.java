package io.github.sasanktadepalli.ecommerce.users;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest                                   // the whole app, like contextLoads
public abstract class PostgresIntegrationTest {   // abstract: never run by itself

    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");   // same version as docker-compose

    static {
        postgres.start();                             // once, for every test class
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("users.db.password", postgres::getPassword);  // the validated property
    }
}
