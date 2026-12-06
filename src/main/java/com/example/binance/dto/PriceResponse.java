package com.example.binance.dto;

import com.example.binance.domain.PriceEntity;
import java.time.Instant;

public record PriceResponse(String symbol, String price, Instant fetchedAt) {

  public static PriceResponse from(PriceEntity entity) {
    return new PriceResponse(entity.getSymbol(),
        entity.getPrice().stripTrailingZeros().toPlainString(), entity.getFetchedAt());
  }
}
