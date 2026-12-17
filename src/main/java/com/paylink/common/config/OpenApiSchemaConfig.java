package com.paylink.common.config;

import com.paylink.common.exception.ApiErrorResponse;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the shared error payload schema used by endpoint response annotations. */
@Configuration
public class OpenApiSchemaConfig {

  @Bean
  public OpenApiCustomizer apiErrorSchemaCustomizer() {
    return openApi -> {
      Schema<?> errorSchema =
          ModelConverters.getInstance()
              .resolveAsResolvedSchema(new AnnotatedType(ApiErrorResponse.class))
              .schema;
      if (openApi.getComponents() == null) {
        openApi.setComponents(new io.swagger.v3.oas.models.Components());
      }
      if (errorSchema != null) {
        if (openApi.getComponents().getSchemas() == null) {
          openApi.getComponents().setSchemas(new java.util.LinkedHashMap<>());
        }
        openApi.getComponents().getSchemas().putIfAbsent("ApiErrorResponse", errorSchema);
      }
    };
  }

}
