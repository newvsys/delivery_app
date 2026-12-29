package com.delivery.config;

import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@OpenAPIDefinition(info = @Info(title = "Delivery API", version = "v1",
        description = "Backend API for the delivery web, iOS and Android apps."))
@SecurityScheme(name = OpenApiConfig.BEARER_AUTH, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";

    /** Documents the client headers on every endpoint annotated with {@link ClientHeaders}. */
    @Bean
    OperationCustomizer clientHeadersCustomizer() {
        return (operation, handlerMethod) -> {
            if (handlerMethod.hasMethodAnnotation(ClientHeaders.class)
                    || handlerMethod.getBeanType().isAnnotationPresent(ClientHeaders.class)) {
                StringSchema clientTypes = new StringSchema();
                clientTypes.setEnum(List.of("WEB", "IOS", "ANDROID"));
                operation.addParametersItem(new HeaderParameter()
                        .name(ClientContext.CLIENT_TYPE_HEADER)
                        .required(true)
                        .description("Calling client. WEB receives the refresh token as an HttpOnly cookie; "
                                + "IOS / ANDROID receive it in the response body.")
                        .schema(clientTypes));
                operation.addParametersItem(new HeaderParameter()
                        .name(ClientContext.DEVICE_NAME_HEADER)
                        .required(false)
                        .description("Optional device name shown in session lists, e.g. 'Pixel 8'")
                        .schema(new StringSchema()));
            }
            return operation;
        };
    }
}

