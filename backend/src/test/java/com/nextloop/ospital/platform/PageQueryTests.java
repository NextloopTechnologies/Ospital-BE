package com.nextloop.ospital.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.nextloop.ospital.platform.paging.PageQuery;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PageQueryTests {
  @Test
  void everySortEndsWithTheIdSoPagesDoNotRepeatOrSkipRows() {
    var seen = new java.util.ArrayList<Sort>();
    new PageQuery(0, 10, Sort.by(Sort.Direction.DESC, "status"))
        .run(
            () -> 0,
            (Pageable p) -> {
              seen.add(p.getSort());
              return List.of();
            });
    assertThat(seen.get(0).stream().map(Sort.Order::getProperty)).containsExactly("status", "id");
  }

  @Test
  void lastRowsQueryReversesBothKeys() {
    var seen = new java.util.ArrayList<Sort>();
    new PageQuery(0, -5, Sort.by(Sort.Direction.ASC, "name"))
        .run(
            () -> 1,
            (Pageable p) -> {
              seen.add(p.getSort());
              return List.of();
            });
    assertThat(seen.get(0).stream().map(o -> o.getProperty() + ":" + o.getDirection()))
        .containsExactly("name:DESC", "id:DESC");
  }
}
