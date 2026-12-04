package com.nextloop.ospital;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {
  @Test
  void modulesHaveNoCyclesAndRespectApiBoundaries() {
    ApplicationModules.of(OspitalApplication.class).verify();
  }
}
