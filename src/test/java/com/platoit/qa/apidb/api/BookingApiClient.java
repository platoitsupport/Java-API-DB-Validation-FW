package com.platoit.qa.apidb.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.platoit.qa.apidb.config.FrameworkConfig;
import com.platoit.qa.apidb.model.BookingPayload;
import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.config.RestAssuredConfig;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.net.URI;

import static io.restassured.config.ObjectMapperConfig.objectMapperConfig;
import static io.restassured.RestAssured.given;

public final class BookingApiClient {

    private final URI baseUri;

    public BookingApiClient(FrameworkConfig config) {
        this.baseUri = config.apiBaseUri();
    }

    public Response health() {
        return request().get("/actuator/health");
    }

    public Response createBooking(BookingPayload payload) {
        return request()
                .body(payload)
                .post("/");
    }

    private RequestSpecification request() {
        String basePath = baseUri.getPath() == null || baseUri.getPath().isBlank()
                ? ""
                : baseUri.getPath().replaceAll("/+$", "");
        String origin = baseUri.getScheme() + "://" + baseUri.getRawAuthority();

        return given()
                .config(RestAssuredConfig.config().objectMapperConfig(
                        objectMapperConfig().jackson2ObjectMapperFactory((type, charset) ->
                                new ObjectMapper()
                                        .registerModule(new JavaTimeModule())
                                        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                        )
                ))
                .baseUri(origin)
                .basePath(basePath)
                .contentType("application/json")
                .accept("application/json")
                .filter(new AllureRestAssured());
    }
}
