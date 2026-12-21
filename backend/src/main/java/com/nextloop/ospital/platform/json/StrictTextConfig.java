package com.nextloop.ospital.platform.json;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/**
 * A JSON number, boolean or object where text is expected (and a decimal or text where a whole
 * number is expected) is an error, as in the PoC (class-validator {@code @IsString}). Jackson would
 * otherwise turn {@code 123} into "123".
 */
@Configuration
class StrictTextConfig {
  @Bean
  JsonMapperBuilderCustomizer strictText() {
    return builder ->
        builder
            .withCoercionConfig(
                LogicalType.Textual,
                cfg -> {
                  cfg.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
                  cfg.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
                  cfg.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
                })
            .withCoercionConfig(
                LogicalType.Integer,
                cfg -> {
                  cfg.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
                  cfg.setCoercion(CoercionInputShape.String, CoercionAction.Fail);
                });
  }
}
