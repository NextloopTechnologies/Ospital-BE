package com.nextloop.ospital.platform.paging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongSupplier;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Paging rules of the PoC (docs/migration/inventory.md, Q8):
 *
 * <ul>
 *   <li>{@code skip} 0 or more, {@code take} from -50 to 50, default 10.
 *   <li>{@code take = 0} returns no rows but still the total.
 *   <li>A negative {@code take} returns the last |take| rows, counted back from the end after
 *       skipping {@code skip} rows from the end, still in sort order.
 * </ul>
 */
public record PageQuery(int skip, int take, Sort sort) {
  public static final int DEFAULT_TAKE = 10;
  public static final int MAX_TAKE = 50;

  public <T> PagedResult<T> run(LongSupplier count, Function<Pageable, List<T>> fetch) {
    Sort sort = withTieBreaker(this.sort);
    long total = count.getAsLong();
    if (take == 0) {
      return new PagedResult<>(total, List.of());
    }
    if (take > 0) {
      return new PagedResult<>(total, fetch.apply(new OffsetPageable(skip, take, sort)));
    }
    List<T> rows = new ArrayList<>(fetch.apply(new OffsetPageable(skip, -take, reverse(sort))));
    Collections.reverse(rows);
    return new PagedResult<>(total, rows);
  }

  /** Ends every sort with the id so rows keep one stable order across pages. */
  static Sort withTieBreaker(Sort sort) {
    return sort.getOrderFor("id") == null ? sort.and(Sort.by(Sort.Direction.ASC, "id")) : sort;
  }

  private static Sort reverse(Sort sort) {
    List<Sort.Order> orders = new ArrayList<>();
    for (Sort.Order o : sort) {
      orders.add(o.with(o.isAscending() ? Sort.Direction.DESC : Sort.Direction.ASC));
    }
    return Sort.by(orders);
  }
}
