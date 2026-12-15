package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.platform.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Money travels as text in the API and is stored as numeric(14,2). Text that is not a plain number
 * (digits, optional decimals, no thousands separators) is refused with a clear message.
 */
final class Money {
  private static final BigDecimal LIMIT = new BigDecimal("1000000000000");

  private Money() {}

  static BigDecimal parseOrNull(String field, String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.trim();
    if (!value.matches("-?\\d+(\\.\\d+)?")) {
      throw new ValidationException(
          List.of(field + " must be a number such as 85000 or 85000.50 (no commas)"));
    }
    BigDecimal amount = new BigDecimal(value).setScale(2, RoundingMode.HALF_UP);
    if (amount.abs().compareTo(LIMIT) >= 0) {
      throw new ValidationException(List.of(field + " is too large"));
    }
    return amount;
  }

  static String format(BigDecimal amount) {
    return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }
}
