package com.example.binance.service;

import com.example.binance.domain.PriceSample;
import com.example.binance.repository.PriceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PriceWriteService {

  private final PriceRepository repository;

  public PriceWriteService(PriceRepository repository) {
    this.repository = repository;
  }

  @Transactional
  public boolean save(PriceSample sample) {
    return repository.insertIfAbsent(sample.symbol(), sample.price(), sample.fetchedAt()) == 1;
  }
}
