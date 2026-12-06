package com.example.binance.controller;

import com.example.binance.dto.*;
import com.example.binance.service.PriceService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/prices")
public class PriceController {

  private final PriceService service;

  public PriceController(PriceService service) {
    this.service = service;
  }

  @GetMapping("/latest")
  public PriceResponse latest() {
    return service.latest();
  }

  @GetMapping("/average")
  public AveragePriceResponse average(@RequestParam Instant from, @RequestParam Instant to) {
    return service.average(from, to);
  }

  @GetMapping
  public PricePageResponse history(@RequestParam Instant from, @RequestParam Instant to,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
    return service.history(from, to, page, size);
  }

  @GetMapping("/trend")
  public TrendResponse trend(@RequestParam Instant from, @RequestParam Instant to) {
    return service.trend(from, to);
  }
}
