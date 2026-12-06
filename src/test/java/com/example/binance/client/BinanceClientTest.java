package com.example.binance.client;

import com.example.binance.exception.BinanceRateLimitException;
import com.example.binance.exception.InvalidBinanceResponseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BinanceClientTest {

  private static final String URL = "https://api.binance.com/api/v3/avgPrice?symbol=BNBUSDT";
  private MockRestServiceServer server;
  private BinanceClient client;

  @BeforeEach
  void setUp() {
    var builder = RestClient.builder().baseUrl("https://api.binance.com");
    server = MockRestServiceServer.bindTo(builder).build();
    client = new BinanceClient(builder.build());
  }

  @Test
  void parsesPriceWithoutDouble() {
    server.expect(requestTo(URL)).andRespond(withSuccess("""
        {"mins":5,"price":"9.35751834","closeTime":1694061154503}
        """, MediaType.APPLICATION_JSON));
    assertThat(client.fetchPrice("BNBUSDT")).isEqualByComparingTo(new BigDecimal("9.35751834"));
    server.verify();
  }

  @Test
  void readsRetryAfterFor429() {
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, "75"));
    var exception = catchThrowableOfType(() -> client.fetchPrice("BNBUSDT"),
        BinanceRateLimitException.class);
    assertThat(exception.retryAfter()).isEqualTo(Duration.ofSeconds(75));
    server.verify();
  }

  @Test
  void usesConservativeFallbackFor418() {
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.I_AM_A_TEAPOT));
    var exception = catchThrowableOfType(() -> client.fetchPrice("BNBUSDT"),
        BinanceRateLimitException.class);
    assertThat(exception.retryAfter()).isEqualTo(Duration.ofDays(3));
    server.verify();
  }

  @Test
  void rejectsInvalidPrice() {
    server.expect(requestTo(URL))
        .andRespond(withSuccess("{\"price\":\"-1\"}", MediaType.APPLICATION_JSON));
    assertThatThrownBy(() -> client.fetchPrice("BNBUSDT")).isInstanceOf(
        InvalidBinanceResponseException.class);
    server.verify();
  }

  @Test
  void propagatesServerError() {
    server.expect(requestTo(URL)).andRespond(withServerError());
    assertThatThrownBy(() -> client.fetchPrice("BNBUSDT")).isInstanceOf(
        RestClientResponseException.class);
    server.verify();
  }
}
