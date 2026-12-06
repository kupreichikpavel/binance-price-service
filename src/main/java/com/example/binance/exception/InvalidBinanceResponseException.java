package com.example.binance.exception;

public class InvalidBinanceResponseException extends RuntimeException {

  public InvalidBinanceResponseException(String message) {
    super(message);
  }
}
