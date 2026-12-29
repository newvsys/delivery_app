package com.delivery.verification.client;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.Msg91Properties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.Map;

/**
 * Thin client for the MSG91 OTP widget API ({@code /sendOtp}, {@code /retryOtp}, {@code /verifyOtp}).
 * <p>
 * MSG91 answers with {@code {"type":"success|error","message":"..."}}. For {@code sendOtp} the
 * {@code message} of a successful response is the request id ({@code reqId}) needed to retry/verify.
 * Never logs the auth key or the OTP.
 */
@Slf4j
@Component
public class Msg91OtpClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Msg91Response(String type, String message, String reqId) {
        boolean isSuccess() {
            return "success".equalsIgnoreCase(type);
        }
    }

    private final Msg91Properties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public Msg91OtpClient(Msg91Properties properties, RestClient.Builder builder, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("authkey", properties.authKey())
                .build();
    }

    /**
     * Sends an OTP to the given phone number.
     *
     * @param e164Phone phone in E.164 format, e.g. {@code +919876543210}
     * @return the MSG91 request id used for retry / verify
     */
    public String sendOtp(String e164Phone) {
        Msg91Response response = post("/sendOtp", Map.of(
                "widgetId", properties.widgetId(),
                "identifier", toMsg91Identifier(e164Phone)));
        String reqId = response.reqId() != null ? response.reqId() : response.message();
        if (!response.isSuccess() || reqId == null || reqId.isBlank()) {
            log.warn("MSG91 sendOtp rejected: {}", response.message());
            throw new ApiException(ErrorCode.OTP_PROVIDER_ERROR);
        }
        return reqId;
    }

    /** Resends the OTP of an earlier {@link #sendOtp(String)} request. */
    public void retryOtp(String reqId) {
        Msg91Response response = post("/retryOtp", Map.of(
                "widgetId", properties.widgetId(),
                "tokenAuth", properties.tokenAuth(),
                "reqId", reqId,
                "retryChannel", properties.retryChannel()));
        if (!response.isSuccess()) {
            log.warn("MSG91 retryOtp rejected: {}", response.message());
            throw new ApiException(ErrorCode.OTP_PROVIDER_ERROR);
        }
    }

    /**
     * Verifies the OTP entered by the user.
     *
     * @return {@code true} if MSG91 accepted the OTP, {@code false} if it is wrong / expired
     */
    public boolean verifyOtp(String reqId, String otp) {
        Msg91Response response = post("/verifyOtp", Map.of(
                "widgetId", properties.widgetId(),
                "reqId", reqId,
                "otp", otp));
        if (!response.isSuccess()) {
            log.info("MSG91 verifyOtp rejected: {}", response.message());
        }
        return response.isSuccess();
    }

    /**
     * MSG91 identifier: the full number WITH country code and without '+', e.g. {@code +919876543210 -> 919876543210}.
     * Without the country code MSG91 still answers "success" but the SMS is never delivered.
     */
    static String toMsg91Identifier(String e164Phone) {
        return e164Phone.startsWith("+") ? e164Phone.substring(1) : e164Phone;
    }

    private Msg91Response post(String path, Map<String, Object> body) {
        try {
            return restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().is5xxServerError()) {
                            log.warn("MSG91 {} returned HTTP {}", path, response.getStatusCode().value());
                            throw new ApiException(ErrorCode.OTP_PROVIDER_ERROR);
                        }
                        // 2xx and 4xx both carry a {"type","message"} body
                        return parse(path, response.getBody().readAllBytes());
                    });
        } catch (RestClientException ex) {
            log.warn("MSG91 {} call failed: {}", path, ex.getMessage());
            throw new ApiException(ErrorCode.OTP_PROVIDER_ERROR);
        }
    }

    private Msg91Response parse(String path, byte[] body) {
        if (body == null || body.length == 0) {
            return new Msg91Response("error", "empty response", null);
        }
        try {
            return objectMapper.readValue(body, Msg91Response.class);
        } catch (IOException ex) {
            log.warn("MSG91 {} returned an unparseable response", path);
            throw new ApiException(ErrorCode.OTP_PROVIDER_ERROR);
        }
    }
}

