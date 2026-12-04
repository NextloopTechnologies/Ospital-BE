package com.nextloop.ospital.platform.system;

import org.mapstruct.Mapper;

/** Proves that the MapStruct annotation processor runs on Java 25. */
@Mapper(componentModel = "spring")
interface SystemEventMapper {
  SystemEventView toView(SystemEvent event);

  record SystemEventView(String name, java.time.Instant createdAt) {}
}
