package io.devksh930.concurrency.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "reservation.redis")
public record RedisLockProperties(
    String host,
    int port,
    long waitTimeMs,
    long leaseTimeMs
) {
}
