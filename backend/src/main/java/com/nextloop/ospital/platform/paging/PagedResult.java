package com.nextloop.ospital.platform.paging;

import java.util.List;

/** List envelope used by every list route: {@code {"total": n, "data": [...]}}. */
public record PagedResult<T>(long total, List<T> data) {}
