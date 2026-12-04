# 🤖 AI-Powered Test Failure Analyzer

A lightweight pattern for bolting AI-driven failure triage, smart retries, and
natural-language run summaries onto an existing **Selenium/Selenide + TestNG +
Allure** test automation framework — with **zero changes to existing test
classes**.

This project is a **generic, open-source extraction** of an AI-integration
pattern originally built for an internal enterprise test framework. All
company-specific code, internal URLs, and credentials have been removed and
replaced with a provider-agnostic design that works with **any
OpenAI-compatible chat-completions endpoint** (OpenAI, Azure OpenAI, local
LLMs via Ollama/LM Studio, or any internal LLM gateway your company runs).

---

## ✨ What It Does

| Feature | Description |
|---|---|
| **Failure Root-Cause Analysis** | On every failed test, an LLM call analyzes the stack trace + error message and attaches a structured root-cause report to the Allure report. |
| **Smart Retry** | A fast, pattern-based (no network call) classifier decides whether a failure is transient (timeout, network blip) or a real defect — only transient failures get retried. |
| **Natural-Language Run Summary** | After the suite finishes, an AI-generated summary groups all failures by root cause and suggests next actions — ready to paste into Slack/Teams. |
| **Non-blocking** | All LLM calls are async / fire-and-forget. If the AI endpoint is down or slow, your tests behave exactly as before. |
| **Feature-flagged** | Everything is gated behind a single `ai.enabled` flag. Default is `false` — zero behavior change until you opt in. |

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────┐
│              Your Existing Test Framework                │
│   TestNG Listeners · Allure Reporting · REST clients       │
└───────────────────────────┬────────────────────────────────┘
                            │
                            ▼
                ┌───────────────────────────┐
                │   com.example.ai package   │
                │   ├── AIClient            │  → calls the LLM endpoint
                │   ├── FailureAnalyzer      │  → classifies + analyzes failures
                │   └── RunReportGenerator   │  → generates suite-level summary
                └───────────────┬───────────┘
                                │
                                ▼
                  Any OpenAI-compatible LLM endpoint
```

---

## 📦 Project Structure

```
ai-test-failure-analyzer/
├── src/main/java/com/example/ai/
│   ├── AIClient.java            # REST client for the LLM API
│   ├── FailureAnalyzer.java     # Pattern-based + LLM-based failure classification
│   └── RunReportGenerator.java  # Natural-language suite summary generator
├── src/test/java/com/example/ai/example/
│   ├── SmartRetryAnalyzer.java  # Example TestNG IRetryAnalyzer wiring
│   ├── AllureAIListener.java    # Example Allure TestLifecycleListener wiring
│   └── MaxRetryCount.java       # Example annotation used by SmartRetryAnalyzer
├── docs/AI_Integration_Guide.md # Full design + rollout write-up (generic)
├── gradle.properties.example    # Template for local config (DO NOT commit real keys)
├── build.gradle
├── settings.gradle
├── .gitignore
└── LICENSE
```

---

## 🚀 Quick Start

1. **Copy the `com.example.ai` package** into your own framework (rename the
   package to match your codebase).
2. **Wire it into your existing TestNG `IRetryAnalyzer`** and **Allure
   `TestLifecycleListener`** — see the examples in `src/test/java/.../example/`.
3. **Configure the endpoint** (copy `gradle.properties.example` →
   `gradle.properties`, fill in your own values — never commit this file):

   ```properties
   ai.enabled=true
   ai.apiKey=YOUR_API_KEY
   ai.endpoint=https://YOUR-LLM-GATEWAY/v1/chat/completions
   ai.model=your-model-name
   # Optional, only if your LLM endpoint is behind a corporate proxy
   ai.proxyHost=
   ai.proxyPort=3128
   ```

4. Or pass everything via environment variables in CI (recommended for
   production — see `build.gradle` for the fallback chain):

   ```bash
   export AI_ENABLED=true
   export AI_API_KEY=your-key       # store as a CI secret, never in source
   export AI_ENDPOINT=https://your-llm-gateway/v1/chat/completions
   export AI_MODEL=your-model-name
   ```

5. Run your tests as normal. Failed tests will get an **🤖 AI Failure
   Analysis** attachment in Allure, and the suite will get an **🤖 AI Run
   Summary** attachment after completion.

---

## 🔐 Security Notes

- **Never commit API keys.** Use `gradle.properties.example` as a template,
  keep the real `gradle.properties` in `.gitignore`, and inject secrets via CI
  environment variables / secret stores in production.
- **All LLM calls are outbound only** — no test data is persisted by this
  code beyond the Allure report/attachment files it already writes locally.
- Review your LLM provider's data-handling policy before sending stack
  traces/error messages that might contain sensitive data.

---

## 🧩 Customizing the Classifier

`FailureAnalyzer.quickClassify()` is intentionally simple string/regex
matching — this is where you encode **your own framework's failure
vocabulary** (custom exception types, known flaky integrations, feature-flag
error messages, etc.). The categories shipped here
(`TIMEOUT`, `NETWORK_ERROR`, `ENVIRONMENT`, `ELEMENT_NOT_FOUND`,
`AUTH_ERROR`, `ASSERTION_FAILURE`, `FRAMEWORK_BUG`, `UNKNOWN`) are a generic
starting point — extend the `Set`s in `SmartRetryAnalyzer` and the `if`
chain in `FailureAnalyzer` to match your own domain.

---

## 📄 License

MIT — see [LICENSE](./LICENSE). Use this freely in your own projects.

---

## 🙋 Why This Exists

Most test automation frameworks spend a huge amount of engineer time
manually triaging failures, deciding what to retry, and writing status
updates after a CI run. This project shows a minimal, non-invasive way to
offload all three of those tasks to an LLM — without rewriting a single
existing test.

