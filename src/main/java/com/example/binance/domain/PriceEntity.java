package com.example.binance.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "prices")
public class PriceEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 32)
  private String symbol;

  @Column(nullable = false, precision = 38, scale = 18)
  private BigDecimal price;

  @Column(name = "fetched_at", nullable = false, columnDefinition = "timestamp(0) with time zone")
  private Instant fetchedAt;

  protected PriceEntity() {
  }

  public PriceEntity(String symbol, BigDecimal price, Instant fetchedAt) {
    this.symbol = symbol;
    this.price = price;
    this.fetchedAt = fetchedAt;
  }

  public String getSymbol() {
    return symbol;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public Instant getFetchedAt() {
    return fetchedAt;
  }
}
