package com.nextloop.ospital.platform.persistence;

import java.util.Locale;

/** Builds LIKE patterns from user text; {@code %}, {@code _} and backslash match literally. */
public final class Like {
  /** Escape character to pass to {@code cb.like(expr, pattern, Like.ESCAPE)}. */
  public static final char ESCAPE = '\\';

  private Like() {}

  /** Case-insensitive "contains" pattern; compare it with {@code lower(column)}. */
  public static String contains(String text) {
    String escaped =
        text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    return "%" + escaped + "%";
  }
}
