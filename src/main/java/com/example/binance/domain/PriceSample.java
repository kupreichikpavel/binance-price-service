package com.example.binance.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record PriceSample(String symbol, BigDecimal price, Instant fetchedAt) {

}
