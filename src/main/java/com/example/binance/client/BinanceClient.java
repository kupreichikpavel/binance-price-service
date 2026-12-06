package com.example.binance.client;

import com.example.binance.exception.BinanceRateLimitException;
import com.example.binance.exception.InvalidBinanceResponseException;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;

@Component
public class BinanceClient {

  private static final Duration RATE_LIMIT_FALLBACK = Duration.ofMinutes(1);
  private static final Duration BAN_FALLBACK = Duration.ofDays(3);
  private static final Duration ACCESS_DENIED_FALLBACK = Duration.ofMinutes(5);
  private static final int PRICE_PRECISION = 38;
  private static final int PRICE_SCALE = 18;

  private final RestClient restClient;

  public BinanceClient(RestClient restClient) {
    this.restClient = restClient;
  }

  public BigDecimal fetchPrice(String symbol) {
    BinanceResponse response;
    try {
      response = restClient.get()
          .uri(builder -> builder.path("/api/v3/avgPrice").queryParam("symbol", symbol).build())
          .retrieve().body(BinanceResponse.class);
    } catch (RestClientResponseException e) {
      int status = e.getStatusCode().value();
      if (status == 429 || status == 418 || status == 403 || status == 451) {
        Duration fallback = switch (status) {
          case 418 -> BAN_FALLBACK;
          case 429 -> RATE_LIMIT_FALLBACK;
          default -> ACCESS_DENIED_FALLBACK;
        };
        throw new BinanceRateLimitException(status, retryAfter(e.getResponseHeaders(), fallback),
            e);
      }
      throw e;
    }
    if (response == null || response.price() == null) {
      throw new InvalidBinanceResponseException("Binance response has no price");
    }
    try {
      BigDecimal price = new BigDecimal(response.price()).stripTrailingZeros();
      if (price.signum() <= 0 || price.scale() > PRICE_SCALE
          || (long) price.precision() - price.scale() > PRICE_PRECISION - PRICE_SCALE) {
        throw new InvalidBinanceResponseException(
            "Price is outside the supported positive NUMERIC(38,18) range");
      }
      return price;
    } catch (NumberFormatException | ArithmeticException e) {
      throw new InvalidBinanceResponseException("Binance price is not a valid decimal");
    }
  }

  private Duration retryAfter(HttpHeaders headers, Duration fallback) {
    String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
    if (value != null) {
      try {
        long seconds = Long.parseLong(value.trim());
        if (seconds > 0) {
          return Duration.ofSeconds(seconds);
        }
      } catch (NumberFormatException ignored) {
        // Binance specifies seconds; malformed values use the documented local fallback.
      }
    }
    return fallback;
  }
}
