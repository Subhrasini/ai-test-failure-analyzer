package com.example.ai.example;

import com.example.ai.AIClient;
import com.example.ai.FailureAnalyzer;
import io.qameta.allure.Allure;
import io.qameta.allure.listener.TestLifecycleListener;
import io.qameta.allure.model.Status;
import io.qameta.allure.model.TestResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Example Allure {@link TestLifecycleListener} that attaches an AI-generated
 * root-cause analysis to every failed test, and collects structured failure
 * data that a suite-level listener can later feed into
 * {@link com.example.ai.RunReportGenerator}.
 *
 * <p>The AI call runs on {@link CompletableFuture#runAsync(Runnable)} so it
 * never blocks or slows down the test run -- if the AI endpoint is slow or
 * down, the attachment just won't show up, and nothing else is affected.
 *
 * <p>Register this listener the same way you already register other Allure
 * listeners (e.g. via the {@code META-INF/services} file or your suite's
 * listener configuration).
 */
public class AllureAIListener implements TestLifecycleListener {

    public static final HashSet<String> failedCases = new HashSet<>();

    // Structured failure details for the suite-level AI run summary.
    public static final List<Map<String, String>> failureDetails =
            Collections.synchronizedList(new ArrayList<>());

    @Override
    public void beforeTestStop(TestResult result) {
        var status = result.getStatus();
        if (status != Status.FAILED && status != Status.BROKEN) {
            return;
        }

        var fullPathAsArray = result.getFullName().split("\\.");
        var className = fullPathAsArray[fullPathAsArray.length - 2];
        var methodName = fullPathAsArray[fullPathAsArray.length - 1];
        failedCases.add(className);

        String errorMsg = result.getStatusDetails() != null
                ? result.getStatusDetails().getMessage() : "Unknown error";
        String stackTrace = result.getStatusDetails() != null
                ? result.getStatusDetails().getTrace() : "";
        String category = FailureAnalyzer.quickClassify(errorMsg);

        failureDetails.add(Map.of(
                "class", className,
                "method", methodName,
                "error", errorMsg,
                "stackTrace", stackTrace,
                "category", category
        ));

        if (AIClient.isEnabled()) {
            CompletableFuture.runAsync(() -> {
                try {
                    FailureAnalyzer analyzer = new FailureAnalyzer();
                    String analysis = analyzer.analyzeFailure(
                            className, methodName, errorMsg, stackTrace);
                    Allure.addAttachment(
                            "AI Failure Analysis", "text/plain", analysis);
                } catch (Exception e) {
                    // Don't let an AI/network failure break the test run.
                }
            });
        }
    }
}

