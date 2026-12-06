package com.example.binance.exception;

import java.time.Duration;

public class BinanceRateLimitException extends RuntimeException {

  private final Duration retryAfter;

  public BinanceRateLimitException(int status, Duration retryAfter, Throwable cause) {
    super("Binance returned HTTP " + status, cause);
    this.retryAfter = retryAfter;
  }

  public Duration retryAfter() {
    return retryAfter;
  }
}
