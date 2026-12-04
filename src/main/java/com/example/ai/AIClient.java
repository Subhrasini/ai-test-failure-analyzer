package com.example.ai;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import io.restassured.specification.ProxySpecification;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Thin REST client for any OpenAI-compatible "chat completions" endpoint
 * (OpenAI, Azure OpenAI, a local Ollama/LM Studio server, or an internal
 * company LLM gateway).
 *
 * <p>Everything is gated behind the {@code ai.enabled} flag so this class is
 * completely inert by default -- call sites never need to branch on whether
 * AI is configured; {@link #analyze(String)} just returns an empty string.
 */
public class AIClient {

    private static final Logger log = LoggerFactory.getLogger(AIClient.class);

    private static final String API_KEY = System.getProperty("ai.apiKey", "");
    private static final String ENDPOINT = System.getProperty("ai.endpoint", "");
    private static final String MODEL = System.getProperty("ai.model", "");
    private static final String PROXY_HOST = System.getProperty("ai.proxyHost", "");
    private static final String PROXY_PORT = System.getProperty("ai.proxyPort", "3128");
    private static final boolean ENABLED = Boolean.parseBoolean(
            System.getProperty("ai.enabled", "false"));

    /**
     * Send a prompt to the configured LLM endpoint and return the response text.
     * Returns an empty string if AI is disabled, and a descriptive
     * "AI analysis unavailable: ..." string if the call fails -- never throws.
     */
    public String analyze(String prompt) {
        if (!ENABLED || API_KEY.isEmpty()) {
            log.info("AI analysis is disabled. Set -Dai.enabled=true (and an API key) to enable.");
            return "";
        }

        try {
            JSONObject requestBody = new JSONObject();
            requestBody.put("model", MODEL);
            requestBody.put("temperature", 0.3);
            requestBody.put("max_tokens", 1500);

            JSONArray messages = new JSONArray();
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", "You are a test automation expert analyzing failures "
                            + "from a Selenium/Selenide/TestNG framework."));
            messages.put(new JSONObject()
                    .put("role", "user")
                    .put("content", prompt));
            requestBody.put("messages", messages);

            // Standalone REST-Assured request with its own proxy config, so we
            // don't pollute global JVM proxy settings used by the rest of the suite.
            var reqSpec = RestAssured.given()
                    .header("Authorization", "Bearer " + API_KEY)
                    .header("Content-Type", "application/json")
                    .body(requestBody.toString())
                    .relaxedHTTPSValidation();

            if (!PROXY_HOST.isEmpty()) {
                reqSpec.proxy(ProxySpecification.host(PROXY_HOST)
                        .withPort(Integer.parseInt(PROXY_PORT)));
            }

            Response response = reqSpec
                    .when()
                    .post(ENDPOINT)
                    .then()
                    .extract()
                    .response();

            String rawBody = response.getBody().asString();
            int statusCode = response.getStatusCode();

            if (rawBody == null || rawBody.isBlank()) {
                log.error("AI endpoint returned an empty body (HTTP {})", statusCode);
                return "AI analysis unavailable: empty response from AI endpoint (HTTP " + statusCode + ")";
            }

            String trimmedBody = rawBody.stripLeading();
            if (!trimmedBody.startsWith("{") && !trimmedBody.startsWith("[")) {
                // Not JSON at all -- e.g. an HTML error page, plain-text proxy/auth
                // error, or a truncated body. Surface the raw text instead of letting
                // the JSON parser throw a confusing "must begin with '{'" exception.
                log.error("AI endpoint returned a non-JSON response (HTTP {}): {}",
                        statusCode, truncate(rawBody, 300));
                return "AI analysis unavailable: non-JSON response from AI endpoint (HTTP "
                        + statusCode + "): " + truncate(rawBody, 300);
            }

            if (statusCode < 200 || statusCode >= 300) {
                log.error("AI endpoint returned HTTP {}: {}", statusCode, truncate(rawBody, 300));
                return "AI analysis unavailable: AI endpoint returned HTTP " + statusCode
                        + ": " + truncate(rawBody, 300);
            }

            JSONObject responseJson = new JSONObject(rawBody);
            if (!responseJson.has("choices")) {
                log.error("AI response missing 'choices' field: {}", truncate(rawBody, 300));
                return "AI analysis unavailable: unexpected response shape from AI endpoint: "
                        + truncate(rawBody, 300);
            }

            return responseJson
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");

        } catch (Exception e) {
            log.error("AI analysis failed: {}", e.getMessage());
            return "AI analysis unavailable: " + e.getMessage();
        }
    }

    public static boolean isEnabled() {
        return ENABLED && !API_KEY.isEmpty();
    }

    private static String truncate(String text, int maxLength) {
        if (text == null) return "";
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }
}

