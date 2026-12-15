package com.nextloop.ospital.platform.error;

import java.util.List;

/** A 400 whose body lists several messages, like the PoC's class-validator errors. */
public class ValidationException extends RuntimeException {
  private final List<String> messages;

  public ValidationException(List<String> messages) {
    super(String.join("; ", messages));
    this.messages = List.copyOf(messages);
  }

  public List<String> messages() {
    return messages;
  }
}
