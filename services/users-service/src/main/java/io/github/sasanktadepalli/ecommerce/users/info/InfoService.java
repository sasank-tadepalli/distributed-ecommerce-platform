package io.github.sasanktadepalli.ecommerce.users.info;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
public class InfoService {
    private final Clock clock;
    private final String serviceName;

    public InfoService(Clock clock, @Value("${spring.application.name}") String serviceName) {
        this.clock = clock;
        this.serviceName = serviceName;
    }

    public InfoResponse currentInfo() {
        return new InfoResponse(serviceName, Instant.now(clock));
    }
}
