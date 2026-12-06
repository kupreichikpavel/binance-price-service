package com.example.binance.service;

import com.example.binance.config.BinanceProperties;
import com.example.binance.dto.*;
import com.example.binance.exception.ApiException;
import com.example.binance.repository.PriceRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class PriceService {

  private static final int AVERAGE_SCALE = 18;
  private final PriceRepository repository;
  private final String symbol;

  public PriceService(PriceRepository repository, BinanceProperties properties) {
    this.repository = repository;
    this.symbol = properties.symbol();
  }

  public PriceResponse latest() {
    return repository.findFirstBySymbolOrderByFetchedAtDesc(symbol)
        .map(PriceResponse::from).orElseThrow(PriceService::noData);
  }

  public AveragePriceResponse average(Instant from, Instant to) {
    validateRange(from, to);
    BigDecimal average = repository.averagePrice(symbol, from, to);
    if (average == null) {
      throw noData();
    }
    return new AveragePriceResponse(
        average.setScale(AVERAGE_SCALE, RoundingMode.HALF_UP).stripTrailingZeros());
  }

  public PricePageResponse history(Instant from, Instant to, int page, int size) {
    validateRange(from, to);
    if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
    }
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "fetchedAt"));
    var result = repository.findAllBySymbolAndFetchedAtBetween(symbol, from, to, pageable);
    return new PricePageResponse(result.getContent().stream().map(PriceResponse::from).toList(),
        result.getNumber(), result.getSize(), result.getTotalElements(), result.hasNext());
  }

  public TrendResponse trend(Instant from, Instant to) {
    validateRange(from, to);
    var first = repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(symbol, from, to)
        .orElseThrow(PriceService::noData);
    var last = repository.findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(symbol, from, to)
        .orElseThrow(PriceService::noData);
    if (first.getFetchedAt().equals(last.getFetchedAt())) {
      throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
          "Trend requires at least two observations");
    }
    int comparison = last.getPrice().compareTo(first.getPrice());
    Trend trend = comparison > 0 ? Trend.UPWARD : comparison < 0 ? Trend.DOWNWARD : Trend.FLAT;
    return new TrendResponse(symbol, from, to, trend);
  }

  private static void validateRange(Instant from, Instant to) {
    if (from == null || to == null || from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must be less than or equal to to");
    }
    if (from.getNano() != 0 || to.getNano() != 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Use timestamps with second precision");
    }
    // PostgreSQL timestamptz cannot store the entire java.time.Instant range.
    if (from.isBefore(Instant.parse("0001-01-01T00:00:00Z"))
        || to.isAfter(Instant.parse("9999-12-31T23:59:59Z"))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Date must be between years 0001 and 9999");
    }
  }

  private static ApiException noData() {
    return new ApiException(HttpStatus.NOT_FOUND, "No price observations found");
  }
}
