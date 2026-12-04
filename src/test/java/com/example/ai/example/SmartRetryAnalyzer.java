package com.example.ai.example;

import com.example.ai.FailureAnalyzer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

import java.util.Set;

/**
 * Example TestNG {@link IRetryAnalyzer} that only retries transient/environmental
 * failures, and skips retries for failures that are almost certainly real bugs
 * (retrying those just reproduces the same failure and wastes CI time).
 *
 * <p>Classification uses {@link FailureAnalyzer#quickClassify} -- pure pattern
 * matching, no network call -- so there is zero added latency on retry decisions.
 *
 * <p>Wire this into your TestNG suite the same way you'd wire any retry analyzer,
 * e.g. via {@code @Test(retryAnalyzer = SmartRetryAnalyzer.class)} or a global
 * {@code IAnnotationTransformer}.
 */
public class SmartRetryAnalyzer implements IRetryAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(SmartRetryAnalyzer.class);

    private int count = 0;

    // Categories worth retrying -- these are transient/environmental.
    private static final Set<String> RETRYABLE_CATEGORIES = Set.of(
            "TIMEOUT",
            "NETWORK_ERROR",
            "ENVIRONMENT",
            "CLICK_INTERCEPTED"
    );

    // Categories NOT worth retrying -- these are real issues. Extend this set
    // with your own framework's exception types / error-message patterns.
    private static final Set<String> NON_RETRYABLE_CATEGORIES = Set.of(
            "ASSERTION_FAILURE",  // Real app bug or data mismatch
            "AUTH_ERROR",         // Credentials/permissions issue
            "ELEMENT_NOT_FOUND",  // Likely a real UI change
            "FRAMEWORK_BUG"       // Bug in the test/page-object code itself
    );

    @Override
    public boolean retry(ITestResult iTestResult) {
        MaxRetryCount maxRetryCount = iTestResult.getMethod()
                .getConstructorOrMethod()
                .getMethod()
                .getAnnotation(MaxRetryCount.class);

        int maxRetry = maxRetryCount == null ? 0 : maxRetryCount.value();

        if (!iTestResult.isSuccess()) {
            String category = FailureAnalyzer.quickClassify(iTestResult.getThrowable());

            if (NON_RETRYABLE_CATEGORIES.contains(category)) {
                log.info("Skipping retry for {} - category: {} (non-retryable)",
                        iTestResult.getName(), category);
                iTestResult.setStatus(ITestResult.FAILURE);
                return false;
            }

            if (count < maxRetry) {
                count++;
                log.info("Retrying {} (attempt {}/{}) - category: {} (retryable)",
                        iTestResult.getName(), count, maxRetry, category);
                iTestResult.setStatus(ITestResult.FAILURE);
                return true;
            }
            iTestResult.setStatus(ITestResult.FAILURE);
        } else {
            iTestResult.setStatus(ITestResult.SUCCESS);
        }
        return false;
    }
}

