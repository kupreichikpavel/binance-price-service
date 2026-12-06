package com.example.binance.repository;

import com.example.binance.domain.PriceEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface PriceRepository extends JpaRepository<PriceEntity, Long> {

  Optional<PriceEntity> findFirstBySymbolOrderByFetchedAtDesc(String symbol);

  Page<PriceEntity> findAllBySymbolAndFetchedAtBetween(String symbol, Instant from, Instant to,
      Pageable pageable);

  Optional<PriceEntity> findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(String symbol,
      Instant from, Instant to);

  Optional<PriceEntity> findFirstBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(String symbol,
      Instant from, Instant to);

  @Query(value = """
      SELECT AVG(price) FROM prices
      WHERE symbol = :symbol AND fetched_at BETWEEN :from AND :to
      """, nativeQuery = true)
  BigDecimal averagePrice(@Param("symbol") String symbol, @Param("from") Instant from,
      @Param("to") Instant to);

  @Modifying
  @Query(value = """
      INSERT INTO prices(symbol, price, fetched_at)
      VALUES (:symbol, :price, :fetchedAt)
      ON CONFLICT (symbol, fetched_at) DO NOTHING
      """, nativeQuery = true)
  int insertIfAbsent(@Param("symbol") String symbol, @Param("price") BigDecimal price,
      @Param("fetchedAt") Instant fetchedAt);
}
