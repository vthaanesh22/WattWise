package com.wattwise.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.wattwise.util.JsonCodec;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Shared base handler for JSON {@code POST} API endpoints.
 */
public abstract class AbstractJsonPostHandler implements HttpHandler {

    private final int maxBodyBytes;

    protected AbstractJsonPostHandler(int maxBodyBytes) {
        this.maxBodyBytes = maxBodyBytes;
    }

    @Override
    public final void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendJson(exchange, 405, JsonCodec.toErrorJson("Method not allowed. Use POST."));
            return;
        }

        try {
            String body = readBody(exchange.getRequestBody(), maxBodyBytes);
            String responseJson = handlePost(body);
            sendJson(exchange, 200, responseJson);
        } catch (IllegalArgumentException ex) {
            sendJson(exchange, 400, JsonCodec.toErrorJson(ex.getMessage()));
        } catch (Exception ex) {
            sendJson(exchange, 500, JsonCodec.toErrorJson("Internal server error."));
        }
    }

    protected abstract String handlePost(String requestBody);

    protected static String readBody(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int total = 0;
        int read;
        while ((read = input.read(chunk)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IllegalArgumentException(
                        "Request body exceeds " + (maxBytes / 1024) + " KB limit.");
            }
            buffer.write(chunk, 0, read);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    protected static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendBytes(exchange, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    protected static void sendBytes(HttpExchange exchange, int status, String contentType, byte[] bytes)
            throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }
}
