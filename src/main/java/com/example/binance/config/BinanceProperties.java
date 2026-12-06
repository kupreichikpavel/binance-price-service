package com.example.binance.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "binance")
public record BinanceProperties(
    @NotNull URI baseUrl,
    @NotBlank @Pattern(regexp = "[A-Z0-9]{1,32}") String symbol,
    @NotNull Duration pollInterval,
    @NotNull Duration connectTimeout,
    @NotNull Duration readTimeout,
    boolean schedulingEnabled) {

  public BinanceProperties {
    if (baseUrl == null || baseUrl.getHost() == null
        || !("https".equalsIgnoreCase(baseUrl.getScheme()) || "http".equalsIgnoreCase(
        baseUrl.getScheme()))) {
      throw new IllegalArgumentException("BINANCE_BASE_URL must be an absolute HTTP(S) URL");
    }
    if (pollInterval == null || pollInterval.compareTo(Duration.ofSeconds(1)) < 0) {
      throw new IllegalArgumentException("BINANCE_POLL_INTERVAL must be at least PT1S");
    }
    if (connectTimeout == null || connectTimeout.toMillis() < 1
        || connectTimeout.toMillis() > Integer.MAX_VALUE
        || readTimeout == null || readTimeout.toMillis() < 1
        || readTimeout.toMillis() > Integer.MAX_VALUE) {
      throw new IllegalArgumentException(
          "HTTP timeouts must be positive and fit into milliseconds (int)");
    }
  }
}
