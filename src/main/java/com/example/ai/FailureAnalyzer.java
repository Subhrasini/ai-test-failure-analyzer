package com.example.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Analyzes individual test failures.
 *
 * <p>There are two speeds of classification here, by design:
 * <ul>
 *   <li>{@link #quickClassify} -- pure string/regex matching, no network call.
 *       Fast enough to run in a retry decision on every failure.</li>
 *   <li>{@link #analyzeFailure} -- a full LLM call that produces a human-readable
 *       root-cause report, meant to be attached to a test report asynchronously
 *       (so it never slows down the actual test run).</li>
 * </ul>
 */
public class FailureAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(FailureAnalyzer.class);

    private final AIClient aiClient;

    public FailureAnalyzer() {
        this.aiClient = new AIClient();
    }

    /**
     * Analyze a single test failure and return an AI-generated root-cause analysis.
     */
    public String analyzeFailure(String testClass, String testMethod,
                                  String errorMessage, String stackTrace) {

        String quickCategory = quickClassify(errorMessage);

        String prompt = String.format(
                "Analyze this test failure from a Selenium/Selenide/TestNG automation framework.\n\n"
                + "Test Class: %s\n"
                + "Test Method: %s\n"
                + "Pattern-based pre-classification: %s\n"
                + "Error Message: %s\n"
                + "Stack Trace (truncated):\n%s\n\n"
                + "Common failure patterns, for reference:\n"
                + "- NullPointerException / IndexOutOfBoundsException in page-object or helper code "
                + "=> likely a bug in the test/framework code itself (FRAMEWORK_BUG)\n"
                + "- Timeouts waiting on page conditions => could be a slow environment or a genuine "
                + "UI regression (TIMEOUT)\n"
                + "- \"session not created\" / grid/container errors => remote browser infrastructure "
                + "issue, not a product bug (ENVIRONMENT)\n"
                + "- ElementClickIntercepted / overlay blocking a click => often transient, but can "
                + "indicate a real UI regression (CLICK_INTERCEPTED)\n"
                + "- 401/403/unauthorized => stale or invalid test credentials (AUTH_ERROR)\n\n"
                + "Provide a concise analysis:\n"
                + "1. CATEGORY: [BUG_IN_APP | TEST_ISSUE | ENVIRONMENT | DATA_ISSUE]\n"
                + "2. ROOT CAUSE: One-line explanation of why this failed\n"
                + "3. CONFIDENCE: 0.0 to 1.0\n"
                + "4. SUGGESTED FIX: Specific actionable fix\n"
                + "5. SHOULD RETRY: Yes/No (is this a transient failure?)",
                testClass,
                testMethod,
                quickCategory,
                truncate(errorMessage, 500),
                truncate(stackTrace, 2000)
        );

        return aiClient.analyze(prompt);
    }

    /**
     * Quick classification without an LLM -- pattern-based, for use in a
     * {@code IRetryAnalyzer} where speed matters (no network call).
     */
    public static String quickClassify(Throwable error) {
        if (error == null) return "UNKNOWN";
        String className = error.getClass().getName().toLowerCase();
        String msg = error.getMessage() != null ? error.getMessage().toLowerCase() : "";
        return quickClassify(className, msg, error instanceof AssertionError);
    }

    /**
     * Same pattern-based classification as {@link #quickClassify(Throwable)}, but usable
     * when only an error message string is available (e.g. from a report's result object,
     * where the original Throwable/type has already been lost).
     */
    public static String quickClassify(String errorMessage) {
        if (errorMessage == null) return "UNKNOWN";
        String msg = errorMessage.toLowerCase();
        return quickClassify(msg, msg, msg.contains("assertionerror") || msg.contains("assertionfailederror"));
    }

    private static String quickClassify(String className, String msg, boolean isAssertion) {
        // Remote browser grid/container session problems -- checked before the generic
        // TIMEOUT rule below, since "session timed out or not found" would otherwise
        // match on "timed out".
        if (className.contains("nosuchsessionexception") || msg.contains("session not created")
                || msg.contains("session timed out or not found") || msg.contains("grid"))
            return "ENVIRONMENT";

        // Bugs in test/page-object code: null page elements, empty collections indexed
        // unconditionally. Retrying reproduces the exact same failure, so these must be
        // flagged as non-retryable code defects, not flaky tests.
        if (className.contains("nullpointerexception") || className.contains("indexoutofboundsexception")
                || className.contains("stringindexoutofboundsexception"))
            return "FRAMEWORK_BUG";

        if (className.contains("elementclickinterceptedexception") || msg.contains("click intercepted"))
            return "CLICK_INTERCEPTED";

        if (msg.contains("timeout") || msg.contains("condition not met")
                || msg.contains("timed out"))
            return "TIMEOUT";
        if (msg.contains("element not found") || msg.contains("no such element")
                || msg.contains("not visible"))
            return "ELEMENT_NOT_FOUND";
        if (msg.contains("connection refused") || msg.contains("502")
                || msg.contains("503") || msg.contains("unreachable"))
            return "NETWORK_ERROR";
        if (msg.contains("401") || msg.contains("403")
                || msg.contains("unauthorized") || msg.contains("access denied"))
            return "AUTH_ERROR";
        if (msg.contains("webdriver"))
            return "ENVIRONMENT";
        if (isAssertion)
            return "ASSERTION_FAILURE";

        return "UNKNOWN";
    }

    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }
}

