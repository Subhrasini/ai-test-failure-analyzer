package com.example.ai.example;

import com.example.ai.AIClient;
import com.example.ai.RunReportGenerator;

/**
 * Example "end of suite" hook that generates an AI-powered natural-language
 * summary from the failures collected by {@link AllureAIListener}.
 *
 * <p>Call {@link #generateAndPrintSummary(int, int, int, String)} from your
 * suite's {@code @AfterSuite} (TestNG) or equivalent hook.
 */
public final class SuiteSummaryExample {

    private SuiteSummaryExample() {
    }

    public static void generateAndPrintSummary(int totalTests, int passed, int skipped, String duration) {
        if (!AIClient.isEnabled() || AllureAIListener.failureDetails.isEmpty()) {
            return;
        }

        RunReportGenerator generator = new RunReportGenerator();
        String summary = generator.generateSummary(
                totalTests,
                passed,
                AllureAIListener.failureDetails.size(),
                skipped,
                duration,
                AllureAIListener.failureDetails
        );

        System.out.println("AI Run Summary:\n" + summary);

        // In a real suite you'd likely also:
        //  - write `summary` to a file and attach it to your report tool
        //  - POST it to a Slack/Teams webhook
    }
}

