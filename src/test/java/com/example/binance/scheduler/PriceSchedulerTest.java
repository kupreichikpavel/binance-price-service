package com.example.binance.scheduler;

import com.example.binance.client.BinanceClient;
import com.example.binance.exception.BinanceRateLimitException;
import com.example.binance.config.BinanceProperties;
import com.example.binance.domain.PriceSample;
import com.example.binance.service.PriceWriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.mockito.Mockito.*;

class PriceSchedulerTest {

  private static final String SYMBOL = "BNBUSDT";
  private static final Instant NOW = Instant.parse("2026-09-01T00:00:00Z");
  private final Clock clock = mock(Clock.class);
  private final BinanceClient client = mock(BinanceClient.class);
  private final PriceWriteService writer = mock(PriceWriteService.class);
  private PriceScheduler scheduler;

  @BeforeEach
  void setUp() {
    when(clock.instant()).thenReturn(NOW);
    var properties = new BinanceProperties(URI.create("https://api.binance.com"), SYMBOL,
        Duration.ofSeconds(30), Duration.ofSeconds(3), Duration.ofSeconds(5), true);
    scheduler = new PriceScheduler(client, writer, properties, clock);
  }

  @Test
  void timeoutDoesNotStopSubsequentPoll() {
    when(client.fetchPrice(SYMBOL)).thenThrow(new ResourceAccessException("timeout"))
        .thenReturn(BigDecimal.TEN);
    scheduler.poll();
    verifyNoInteractions(writer);
    when(clock.instant()).thenReturn(NOW.plusSeconds(30));
    scheduler.poll();
    verify(writer).save(new PriceSample(SYMBOL, BigDecimal.TEN, NOW.plusSeconds(30)));
  }

  @Test
  void rateLimitSkipsRequestsUntilRetryAfter() {
    when(client.fetchPrice(SYMBOL)).thenThrow(
            new BinanceRateLimitException(429, Duration.ofSeconds(60), null))
        .thenReturn(BigDecimal.TEN);
    scheduler.poll();
    when(clock.instant()).thenReturn(NOW.plusSeconds(30));
    scheduler.poll();
    verify(client, times(1)).fetchPrice(SYMBOL);
    verifyNoInteractions(writer);
    when(clock.instant()).thenReturn(NOW.plusSeconds(60));
    scheduler.poll();
    verify(client, times(2)).fetchPrice(SYMBOL);
    verify(writer).save(new PriceSample(SYMBOL, BigDecimal.TEN, NOW.plusSeconds(60)));
  }

  @Test
  void retriesSameSampleWithoutAnotherRequestAfterDatabaseFailure() {
    var sample = new PriceSample(SYMBOL, BigDecimal.TEN, NOW);
    when(client.fetchPrice(SYMBOL)).thenReturn(BigDecimal.TEN);
    when(writer.save(sample)).thenThrow(new DataAccessResourceFailureException("database offline"))
        .thenReturn(true);
    scheduler.poll();
    when(clock.instant()).thenReturn(NOW.plusSeconds(30));
    scheduler.poll();
    verify(client, times(1)).fetchPrice(SYMBOL);
    verify(writer, times(2)).save(sample);
    when(clock.instant()).thenReturn(NOW.plusSeconds(60));
    scheduler.poll();
    verify(client, times(2)).fetchPrice(SYMBOL);
    verify(writer).save(new PriceSample(SYMBOL, BigDecimal.TEN, NOW.plusSeconds(60)));
  }
}
