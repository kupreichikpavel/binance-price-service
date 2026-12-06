package com.example.binance.scheduler;

import com.example.binance.client.BinanceClient;
import com.example.binance.exception.BinanceRateLimitException;
import com.example.binance.exception.InvalidBinanceResponseException;
import com.example.binance.config.BinanceProperties;
import com.example.binance.domain.PriceSample;
import com.example.binance.service.PriceWriteService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@ConditionalOnProperty(name = "binance.scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class PriceScheduler {

  private static final Logger log = LoggerFactory.getLogger(PriceScheduler.class);
  private final BinanceClient client;
  private final PriceWriteService writer;
  private final BinanceProperties properties;
  private final Clock clock;

  // Accessed only by the single fixed-delay scheduled task.
  private Instant nextAllowedRequest = Instant.MIN;
  private PriceSample pending;

  public PriceScheduler(BinanceClient client, PriceWriteService writer,
      BinanceProperties properties, Clock clock) {
    this.client = client;
    this.writer = writer;
    this.properties = properties;
    this.clock = clock;
  }

  @Scheduled(fixedDelayString = "${binance.poll-interval}")
  public void poll() {
    if (pending != null) {
      persistPending();
      return;
    }
    if (clock.instant().isBefore(nextAllowedRequest)) {
      return;
    }
    try {
      var price = client.fetchPrice(properties.symbol());
      pending = new PriceSample(properties.symbol(), price,
          clock.instant().truncatedTo(ChronoUnit.SECONDS));
    } catch (BinanceRateLimitException e) {
      try {
        nextAllowedRequest = clock.instant().plus(e.retryAfter());
      } catch (java.time.DateTimeException | ArithmeticException overflow) {
        nextAllowedRequest = Instant.MAX;
      }
      log.warn("{}; next permitted request at {}", e.getMessage(), nextAllowedRequest);
      return;
    } catch (RestClientException | InvalidBinanceResponseException e) {
      log.warn("Binance poll failed for {}: {}", properties.symbol(), e.getMessage());
      return;
    }
    persistPending();
  }

  private void persistPending() {
    try {
      boolean inserted = writer.save(pending);
      if (inserted) {
        log.debug("Saved {} at {}", pending.symbol(), pending.fetchedAt());
      } else {
        log.info("Observation already exists: {} at {}", pending.symbol(), pending.fetchedAt());
      }
      // Transactional proxy returns only after commit; a failed commit leaves the sample pending.
      pending = null;
    } catch (DataAccessException | TransactionException e) {
      log.error("Could not save {} at {}; will retry the same observation", pending.symbol(),
          pending.fetchedAt(), e);
    }
  }
}
