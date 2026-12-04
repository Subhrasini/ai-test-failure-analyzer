# AI Integration Guide — AI-Powered Test Failure Analyzer

## How to Integrate AI Into an Existing Test Automation Framework

---

## 📋 Executive Summary

This document outlines a pattern for integrating AI (any OpenAI-compatible
LLM endpoint) into an existing Selenium/Selenide + TestNG + Allure test
automation framework. The integration:

- **Requires zero changes** to existing test classes
- **Reuses existing infrastructure** (an HTTP client, your existing report
  tool, your existing TestNG listeners)
- **Adds 3 new Java classes** and wires them into 2-3 existing extension
  points (a retry analyzer and a report listener)
- **Enables**: AI failure root-cause analysis, smart retry, natural-language
  run reports — all embedded directly in your test report

---

## 🏗️ Architecture Overview

```
┌──────────────────────────────────────────────────────────────┐
│                  Your Test Framework                          │
│                                                                │
│   Existing Components (No Changes to Test Classes)            │
│   ┌──────────────┐  ┌──────────────┐  ┌──────────────────┐   │
│   │   TestNG      │  │   Allure     │  │   HTTP Client     │   │
│   │   Listeners   │  │   Listener   │  │   (REST-Assured)  │   │
│   └──────┬───────┘  └──────┬───────┘  └──────────────────┘   │
│          │                 │                                  │
│   ───────┼─────────────────┼──────────────────────────────────│
│          ▼                 ▼                                  │
│   ┌──────────────────────────────────────────┐                │
│   │     NEW: com.example.ai                  │                │
│   │     ├── AIClient.java          (LLM API) │                │
│   │     ├── FailureAnalyzer.java   (Triage)  │                │
│   │     └── RunReportGenerator.java(Summary) │                │
│   └──────────────────┬───────────────────────┘                │
│                      │                                         │
│   ───────────────────┼─────────────────────────────────────────│
│                      ▼                                         │
│   WIRED IN VIA:                                                │
│   ├── AllureAIListener         (attach AI analysis on fail)   │
│   ├── SuiteSummaryExample      (AI summary after suite)       │
│   └── SmartRetryAnalyzer       (smart retry by category)      │
│                                                                │
└──────────────────────────────────────────────────────────────┘
                       │
                       ▼
          Any OpenAI-compatible LLM endpoint
```

---

## 📦 What You Add

| Type | File | Purpose |
|------|------|---------|
| **NEW** | `AIClient.java` | REST client for LLM API calls |
| **NEW** | `FailureAnalyzer.java` | Analyzes + classifies failures |
| **NEW** | `RunReportGenerator.java` | Generates natural-language run summaries |
| **WIRE INTO** | your report listener | Attach AI analysis to failed tests |
| **WIRE INTO** | your suite teardown hook | Generate AI summary after suite |
| **WIRE INTO** | your retry analyzer | Smart retry — only retry transient failures |
| **CONFIGURE** | `gradle.properties` / CI secrets | API key and endpoint |

---

## 🔧 Implementation Details

### Step 1: No Exotic Dependencies Needed

Any HTTP client works. This reference implementation uses REST-Assured + org.json,
since those are already common in Java test frameworks — swap for whatever
your framework already uses (OkHttp, Apache HttpClient, etc.).

### Step 2 – 4: Core Classes

See `src/main/java/com/example/ai/`:
- `AIClient.java` — single entry point for all LLM calls, feature-flagged,
  defensive against non-JSON/HTTP-error responses.
- `FailureAnalyzer.java` — `quickClassify()` (pattern-based, no network call,
  used for retry decisions) and `analyzeFailure()` (full LLM call for a
  human-readable root-cause report).
- `RunReportGenerator.java` — builds one prompt summarizing all failures in a
  run and returns a natural-language summary.

### Step 5 – 7: Wiring Examples

See `src/test/java/com/example/ai/example/`:
- `AllureAIListener.java` — a `TestLifecycleListener` that attaches AI
  analysis to failed tests, asynchronously.
- `SmartRetryAnalyzer.java` — an `IRetryAnalyzer` that skips retries for
  non-transient failure categories.
- `SuiteSummaryExample.java` — called at the end of a suite to produce the
  natural-language run summary.

### Step 8: Configuration

#### Option A — Gradle Properties (for local runs)
```properties
# gradle.properties (never commit the real file — see .gitignore)
ai.enabled=true
ai.apiKey=your-api-key-here
ai.endpoint=https://your-llm-gateway/v1/chat/completions
ai.model=your-model-name
```

#### Option B — CI/CD Environment Variables (recommended for production)
```groovy
// build.gradle
test {
    systemProperty 'ai.apiKey', findProperty('ai.apiKey') ?: System.getenv('AI_API_KEY') ?: ''
    systemProperty 'ai.endpoint', findProperty('ai.endpoint') ?: System.getenv('AI_ENDPOINT') ?: ''
    systemProperty 'ai.model', findProperty('ai.model') ?: System.getenv('AI_MODEL') ?: ''
    systemProperty 'ai.enabled', findProperty('ai.enabled') ?: System.getenv('AI_ENABLED') ?: 'false'
}
```

#### CI Pipeline (generic example)
```groovy
environment {
    AI_API_KEY  = credentials('llm-api-key')   // store as a CI secret
    AI_ENDPOINT = 'https://your-llm-gateway/v1/chat/completions'
    AI_MODEL    = 'your-model-name'
    AI_ENABLED  = 'true'
}
```

---

## 🎯 What You Get After Integration

### Per Failed Test
```
┌─────────────────────────────────────────────┐
│  ❌ CheckoutTest.testSaveOrder               │
│                                              │
│  📎 Attachments:                             │
│  ├── Screenshot.png        (existing)        │
│  ├── Test Logs             (existing)        │
│  └── 🤖 AI Failure Analysis  (NEW)           │
│       ├── CATEGORY: BUG_IN_APP               │
│       ├── ROOT CAUSE: Save button removed    │
│       │   from DOM in latest deploy          │
│       ├── CONFIDENCE: 0.87                   │
│       ├── SUGGESTED FIX: Selector may have    │
│       │   changed to [data-testid='save']    │
│       └── SHOULD RETRY: No                   │
└─────────────────────────────────────────────┘
```

### Suite Level
```
┌─────────────────────────────────────────────┐
│  📎 🤖 AI Run Summary                        │
│  🔴 12/200 failed (94% pass rate)            │
│  • 8 timeouts → grid capacity limit          │
│  • 3 checkout failures → missing save button │
│  • 1 flaky → DenyIntervalsTest               │
│  → Scale grid capacity                       │
│  → Investigate latest deploy                 │
└─────────────────────────────────────────────┘
```

### Smart Retry Behavior
```
Before (wastes time):
  ❌ testSaveOrder failed (app bug) → retry 1 → fail → retry 2 → fail

After (AI-classified):
  ❌ testSaveOrder failed (ASSERTION_FAILURE) → skip retry → save time
  ❌ testBulkAction failed (TIMEOUT) → retry 1 → ✅ pass
```

---

## ⚠️ Important Notes

1. **AI Never Blocks Tests** — all LLM calls run async; if the API is slow or
   down, tests run exactly as before.
2. **Feature Flag** — everything is gated behind `ai.enabled=true`, default
   `false`.
3. **No Test Class Changes** — all integration happens in listeners/utilities.
4. **API Key Security** — never commit API keys; use CI secrets.
5. **Smart Retry is Pattern-Based** — `quickClassify()` uses string matching
   (no LLM call), so retry decisions add zero latency.

---

*Document Version: 1.0 (generic/open-source edition) | Framework: TestNG + Selenide + Allure + REST-Assured*


