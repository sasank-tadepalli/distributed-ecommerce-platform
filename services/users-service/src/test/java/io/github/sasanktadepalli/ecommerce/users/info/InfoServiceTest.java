package io.github.sasanktadepalli.ecommerce.users.info;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class InfoServiceTest {

    @Test
    void currentInfoReturnsServiceNameAndClockTime() {
        // Arrange: a clock frozen at a known instant
        Instant fixedInstant = Instant.parse("2026-12-02T10:00:00Z");
        Clock fixedClock = Clock.fixed(fixedInstant, ZoneOffset.UTC);
        InfoService service = new InfoService(fixedClock, "users-service");

        // Act
        InfoResponse response = service.currentInfo();

        // Assert
        assertThat(response).isEqualTo(new InfoResponse("users-service", fixedInstant));
    }
}
