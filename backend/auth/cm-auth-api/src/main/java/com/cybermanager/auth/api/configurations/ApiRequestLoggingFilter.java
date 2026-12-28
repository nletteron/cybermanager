package com.cybermanager.auth.api.configurations;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class ApiRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final int MAX_PAYLOAD_LENGTH = 1_500;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain) throws ServletException, IOException {

        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request, MAX_PAYLOAD_LENGTH);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        String correlationId = resolveCorrelationId(request);
        long startedAt = System.currentTimeMillis();

        MDC.put("correlationId", correlationId);
        wrappedResponse.setHeader(CORRELATION_ID_HEADER, correlationId);
        wrappedResponse.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        wrappedResponse.setHeader("Pragma", "no-cache");
        wrappedResponse.setDateHeader("Expires", 0);

        LOGGER.info(
                "API request started correlationId={} method={} path={} query={}",
                correlationId,
                request.getMethod(),
                request.getRequestURI(),
                sanitize(request.getQueryString())
        );

        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            long durationMs = System.currentTimeMillis() - startedAt;
            logCompletion(correlationId, wrappedRequest, wrappedResponse, durationMs);
            logPayloads(correlationId, wrappedRequest, wrappedResponse);
            wrappedResponse.copyBodyToResponse();
            MDC.remove("correlationId");
        }

    }

    private void logCompletion(String correlationId, HttpServletRequest request, HttpServletResponse response, long durationMs) {
        int status = response.getStatus();
        String message = "API request completed correlationId={} method={} path={} status={} durationMs={}";

        if (status >= 500) {
            LOGGER.error(message, correlationId, request.getMethod(), request.getRequestURI(), status, durationMs);
        } else if (status >= 400) {
            LOGGER.warn(message, correlationId, request.getMethod(), request.getRequestURI(), status, durationMs);
        } else {
            LOGGER.info(message, correlationId, request.getMethod(), request.getRequestURI(), status, durationMs);
        }
    }

    private void logPayloads(String correlationId, ContentCachingRequestWrapper request, ContentCachingResponseWrapper response) {
        if (LOGGER.isDebugEnabled()) {
            byte[] requestBody = request.getContentAsByteArray();
            String requestPayload = requestBody.length >= MAX_PAYLOAD_LENGTH
                    ? "<payload truncated>"
                    : extractPayload(requestBody, request.getCharacterEncoding(), request.getContentType());
            LOGGER.debug(
                    "API request payload correlationId={} body={}",
                    correlationId,
                    requestPayload
            );
            LOGGER.debug(
                    "API response payload correlationId={} body={}",
                    correlationId,
                    extractPayload(response.getContentAsByteArray(), response.getCharacterEncoding(), response.getContentType())
            );
        }
    }

    private String extractPayload(byte[] body, String encoding, String contentType) {
        String result;

        if (body == null || body.length == 0) {
            result = "<empty>";
        } else if (contentType == null || (!contentType.contains("json") && !contentType.startsWith("text/"))) {
            result = "<non-textual>";
        } else {
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            String payload = new String(body, charset);
            String sanitized = sanitize(payload);
            result = sanitized.length() <= MAX_PAYLOAD_LENGTH
                    ? sanitized
                    : sanitized.substring(0, MAX_PAYLOAD_LENGTH) + "...";
        }

        return result;
    }

    private String sanitize(String value) {
        String result;

        if (value == null || value.isBlank()) {
            result = value;
        } else {
            result = value
                    .replaceAll("(?i)(\"(?:password|token|authorization|cookie|secret)\"\\s*:\\s*\")([^\"]+)(\")", "$1[REDACTED]$3")
                    .replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/=]+", "$1[REDACTED]");
        }

        return result;
    }

    private String resolveCorrelationId(HttpServletRequest request) {
        String existing = request.getHeader(CORRELATION_ID_HEADER);
        String result;

        if (existing != null && !existing.isBlank()) {
            result = existing.trim();
        } else {
            result = UUID.randomUUID().toString();
        }

        return result;
    }

}
