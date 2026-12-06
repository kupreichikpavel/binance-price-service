package com.example.binance;

import com.example.binance.domain.PriceSample;
import com.example.binance.repository.PriceRepository;
import com.example.binance.service.PriceWriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(properties = {"binance.scheduling-enabled=false", "binance.symbol=BNBUSDT"})
@AutoConfigureMockMvc
class PriceApiIntegrationTest {

  private static final String BASE = "/api/v1/prices";
  private static final String FROM = "2026-09-01T00:00:00Z";
  private static final String TO = "2026-09-01T00:01:00Z";
  @Container
  @ServiceConnection
  static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @Autowired
  MockMvc mvc;
  @Autowired
  PriceWriteService writer;
  @Autowired
  PriceRepository repository;

  @BeforeEach
  void clearDatabase() {
    repository.deleteAllInBatch();
  }

  @Test
  void savesIdempotentlyAndReadsAllFourEndpoints() throws Exception {
    var first = new PriceSample("BNBUSDT", new BigDecimal("10.1"), Instant.parse(FROM));
    var last = new PriceSample("BNBUSDT", new BigDecimal("10.3"), Instant.parse(TO));
    assertThat(writer.save(first)).isTrue();
    assertThat(writer.save(first)).isFalse();
    assertThat(writer.save(last)).isTrue();
    assertThat(writer.save(new PriceSample("BTCUSDT", BigDecimal.ONE, Instant.parse(TO)))).isTrue();
    assertThat(repository.count()).isEqualTo(3);

    mvc.perform(get(BASE + "/latest"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.symbol").value("BNBUSDT"))
        .andExpect(jsonPath("$.price").value("10.3")).andExpect(jsonPath("$.fetchedAt").value(TO));
    mvc.perform(get(BASE + "/average").param("from", FROM).param("to", TO))
        .andExpect(status().isOk()).andExpect(jsonPath("$.averagePrice").value(10.2));
    mvc.perform(get(BASE).param("from", FROM).param("to", TO).param("page", "0").param("size", "1"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].fetchedAt").value(TO))
        .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(1))
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.hasNext").value(true));
    mvc.perform(get(BASE).param("from", FROM).param("to", TO).param("page", "1").param("size", "1"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].fetchedAt").value(FROM))
        .andExpect(jsonPath("$.hasNext").value(false));
    mvc.perform(get(BASE + "/trend").param("from", FROM).param("to", TO))
        .andExpect(status().isOk()).andExpect(jsonPath("$.trend").value("UPWARD"))
        .andExpect(jsonPath("$.start_date").value(FROM))
        .andExpect(jsonPath("$.end_date").value(TO));
  }

  @Test
  void handlesEmptyAndInvalidRequests() throws Exception {
    mvc.perform(get(BASE + "/latest")).andExpect(status().isNotFound());
    mvc.perform(get(BASE + "/average").param("from", FROM).param("to", TO))
        .andExpect(status().isNotFound());
    mvc.perform(get(BASE + "/trend").param("from", FROM).param("to", TO))
        .andExpect(status().isNotFound());
    mvc.perform(get(BASE).param("from", FROM).param("to", TO))
        .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
        .andExpect(jsonPath("$.items.length()").value(0));
    mvc.perform(get(BASE + "/average").param("from", TO).param("to", FROM))
        .andExpect(status().isBadRequest());
    mvc.perform(get(BASE + "/average").param("from", "invalid").param("to", TO))
        .andExpect(status().isBadRequest());
    mvc.perform(get(BASE).param("from", FROM).param("to", TO).param("size", "101"))
        .andExpect(status().isBadRequest());
    mvc.perform(get(BASE + "/average").param("from", FROM)).andExpect(status().isBadRequest());
  }
}
