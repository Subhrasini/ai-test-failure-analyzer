package com.example.ai;

import java.util.List;
import java.util.Map;

/**
 * Generates a natural-language summary of an entire test run -- suitable for
 * posting to Slack/Teams, emailing, or attaching to a CI report.
 */
public class RunReportGenerator {

    private final AIClient aiClient;

    public RunReportGenerator() {
        this.aiClient = new AIClient();
    }

    /**
     * Generate a natural-language summary of the test run.
     */
    public String generateSummary(int totalTests, int passed, int failed,
                                   int skipped, String duration,
                                   List<Map<String, String>> failureDetails) {

        StringBuilder failureList = new StringBuilder();
        for (Map<String, String> failure : failureDetails) {
            failureList.append(String.format("- %s.%s | Error: %s | Category: %s%n",
                    failure.get("class"),
                    failure.get("method"),
                    failure.get("error"),
                    failure.get("category")));
        }

        String prompt = String.format(
                "Generate a concise test run summary for a Slack/Teams message.%n%n"
                + "Results: %d passed, %d failed, %d skipped out of %d total%n"
                + "Duration: %s%n%n"
                + "Failed tests:%n%s%n%n"
                + "Format the summary as:%n"
                + "1. One-line status with pass rate%n"
                + "2. Group failures by root cause (not individual tests)%n"
                + "3. Identify if multiple failures share the same cause%n"
                + "4. End with 1-2 specific action items%n%n"
                + "Keep it under 200 words. Use emoji for status indicators.",
                passed, failed, skipped, totalTests,
                duration, failureList.toString());

        return aiClient.analyze(prompt);
    }
}

