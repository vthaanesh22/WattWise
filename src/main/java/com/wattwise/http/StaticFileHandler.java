package com.wattwise.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Serves static frontend assets (HTML, CSS, JS) from the classpath or local resources directory.
 */
public class StaticFileHandler implements HttpHandler {

    private static final String RESOURCE_PREFIX = "static/";
    private static final Path LOCAL_STATIC_DIR = Path.of("src", "main", "resources", "static");

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "js", "application/javascript; charset=utf-8",
            "svg", "image/svg+xml",
            "json", "application/json; charset=utf-8"
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            exchange.getResponseHeaders().set("Allow", "GET, HEAD");
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        String relativePath = resolveSafeRelativePath(rawPath);
        if (relativePath == null) {
            sendText(exchange, 404, "Not Found");
            return;
        }

        byte[] content = loadAsset(relativePath);
        if (content == null) {
            sendText(exchange, 404, "Not Found");
            return;
        }

        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentTypeFor(relativePath));
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Cache-Control", "no-cache");

        if ("HEAD".equalsIgnoreCase(method)) {
            headers.set("Content-Length", Integer.toString(content.length));
            exchange.sendResponseHeaders(200, -1);
            return;
        }

        exchange.sendResponseHeaders(200, content.length == 0 ? -1 : content.length);
        if (content.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(content);
            }
        }
    }

    private static String resolveSafeRelativePath(String rawPath) {
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            return "index.html";
        }
        String trimmed = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (trimmed.isEmpty() || trimmed.indexOf('\0') >= 0 || trimmed.contains("..")
                || trimmed.contains("\\") || trimmed.startsWith("/")) {
            return null;
        }
        return trimmed;
    }

    private static byte[] loadAsset(String relativePath) throws IOException {
        try (InputStream cpStream = StaticFileHandler.class.getClassLoader()
                .getResourceAsStream(RESOURCE_PREFIX + relativePath)) {
            if (cpStream != null) {
                return cpStream.readAllBytes();
            }
        }

        Path candidate = LOCAL_STATIC_DIR.resolve(relativePath).normalize();
        if (candidate.startsWith(LOCAL_STATIC_DIR.normalize()) && Files.isRegularFile(candidate)) {
            return Files.readAllBytes(candidate);
        }
        return null;
    }

    private static String contentTypeFor(String path) {
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot == path.length() - 1) {
            return "application/octet-stream";
        }
        String ext = path.substring(dot + 1).toLowerCase();
        return CONTENT_TYPES.getOrDefault(ext, "application/octet-stream");
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
