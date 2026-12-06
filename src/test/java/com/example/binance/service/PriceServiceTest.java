package com.example.binance.service;

import com.example.binance.config.BinanceProperties;
import com.example.binance.domain.PriceEntity;
import com.example.binance.dto.Trend;
import com.example.binance.exception.ApiException;
import com.example.binance.repository.PriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PriceServiceTest {

  private static final String SYMBOL = "BNBUSDT";
  private static final Instant FROM = Instant.parse("2026-09-01T00:00:00Z");
  private static final Instant TO = Instant.parse("2026-09-30T00:00:00Z");
  private final PriceRepository repository = mock(PriceRepository.class);
  private PriceService service;

  @BeforeEach
  void setUp() {
    service = new PriceService(repository,
        new BinanceProperties(URI.create("https://api.binance.com"),
            SYMBOL, Duration.ofSeconds(30), Duration.ofSeconds(3), Duration.ofSeconds(5), true));
  }

  @ParameterizedTest
  @CsvSource({"10, 12, UPWARD", "12, 10, DOWNWARD", "10.00, 10.0, FLAT"})
  void calculatesTrend(String first, String last, Trend expected) {
    when(repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
        .thenReturn(Optional.of(new PriceEntity(SYMBOL, new BigDecimal(first), FROM)));
    when(repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(SYMBOL, FROM, TO))
        .thenReturn(Optional.of(new PriceEntity(SYMBOL, new BigDecimal(last), TO)));
    assertThat(service.trend(FROM, TO).trend()).isEqualTo(expected);
  }

  @Test
  void rejectsTrendWithOneObservation() {
    var entity = new PriceEntity(SYMBOL, BigDecimal.TEN, FROM);
    when(repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM,
        TO)).thenReturn(Optional.of(entity));
    when(repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(SYMBOL, FROM,
        TO)).thenReturn(Optional.of(entity));
    assertThat(catchThrowableOfType(() -> service.trend(FROM, TO), ApiException.class).status())
        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
  }

  @Test
  void roundsAverageToDeclaredScale() {
    when(repository.averagePrice(SYMBOL, FROM, TO)).thenReturn(
        new BigDecimal("10.1234567890123456789"));
    assertThat(service.average(FROM, TO).averagePrice()).isEqualByComparingTo(
        "10.123456789012345679");
  }

  @Test
  void returnsNotFoundForEmptyAverage() {
    assertThat(catchThrowableOfType(() -> service.average(FROM, TO), ApiException.class).status())
        .isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  void rejectsReversedIntervalBeforeQuery() {
    assertThat(catchThrowableOfType(() -> service.average(TO, FROM), ApiException.class).status())
        .isEqualTo(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(repository);
  }

  @Test
  void returnsPageMetadata() {
    var pageable = PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "fetchedAt"));
    var row = new PriceEntity(SYMBOL, new BigDecimal("12.00"), TO);
    when(repository.findAllBySymbolAndFetchedAtBetween(SYMBOL, FROM, TO, pageable))
        .thenReturn(new PageImpl<>(List.of(row), pageable, 2));
    var response = service.history(FROM, TO, 0, 1);
    assertThat(response.totalElements()).isEqualTo(2);
    assertThat(response.hasNext()).isTrue();
    assertThat(response.items().get(0).price()).isEqualTo("12");
  }
}
