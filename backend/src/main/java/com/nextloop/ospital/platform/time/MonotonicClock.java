package com.nextloop.ospital.platform.time;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Time that never repeats within this process. Rows created one after another (the documents of one
 * request) must keep their order when sorted by time, and the system clock can return the same
 * value twice. Steps are one microsecond, the precision of the database.
 */
public final class MonotonicClock {
  private static final AtomicReference<Instant> LAST = new AtomicReference<>(Instant.EPOCH);

  private MonotonicClock() {}

  public static Instant now() {
    return LAST.updateAndGet(
        last -> {
          Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
          return now.isAfter(last) ? now : last.plus(1, ChronoUnit.MICROS);
        });
  }
}
