# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A Spring Boot 4.2 / Java 21 REST service (`POST /api/tickets/analyze`) that triages e-commerce support tickets with an LLM through Spring AI 2.1 and a local Ollama. For each ticket it returns a category, a priority, a one-line summary and a suggested first reply.

## Commands

Use the Maven wrapper (`./mvnw` in Git Bash, `.\mvnw.cmd` in PowerShell).

```bash
./mvnw clean package                      # build + tests
./mvnw test                               # all tests
./mvnw test -Dtest=TicketAnalyserApplicationTests            # one test class
./mvnw test -Dtest=TicketAnalyserApplicationTests#contextLoads   # one test method

./mvnw spring-boot:run                                        # real LLM (needs Ollama running + model pulled)
./mvnw spring-boot:run -Dspring-boot.run.profiles=fake        # no LLM, keyword rules + random delay
./mvnw spring-boot:run -Dspring-boot.run.arguments="--server.port=8081"
```

Smoke test:
```bash
curl -X POST http://localhost:8080/api/tickets/analyze -H "Content-Type: application/json" \
  -d '{"subject":"Payment deducted but order not placed","description":"I paid 1500 rupees via UPI and money was debited, but the app shows no order."}'
```

No linter is configured. The only test is the `@SpringBootTest` context-load test.

## Configuration

- `.env` (loaded by `springboot4-dotenv`) provides `OLLAMA_BASE_URL` and `OLLAMA_MODEL`. `application.yaml` maps them to `spring.ai.ollama.*`. `OLLAMA_MODEL` has **no default**, so `.env` (or the env var) must be present for the real analyser.
- `application-fake.yaml` sets the fake analyser's `TicketAnalyser.fake.min-delay-ms` / `max-delay-ms`.

## Architecture

Package root: `com.Rps.TicketAnalyser` (capitalised package names such as `Controller`, `Analyser`, `ExceptionHandler` are intentional and existing; keep them consistent).

- **Analyser selection is by Spring profile.** `TicketAnalyser` is the interface. `SpringAiTicketAnalyser` is `@Profile("!fake")` and `fakeTicketAnalyser` is `@Profile("fake")`. Exactly one bean exists at runtime, and the controller injects the interface. `name()` is reported back in the response's `analyzer` field.
- **LLM call (`SpringAiTicketAnalyser`):** `ChatClient` built from the auto-configured `ChatClient.Builder` with `TicketPrompts.SYSTEM` as the default system prompt. The user template `TicketPrompts.USER` gets `{subject}` / `{description}` via `.param(...)`. The result is mapped with `.entity(TicketAnalysis.class)`.
- **Structured output must stay native.** The prompt uses `.advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)`, so Spring AI sends the `TicketAnalysis` JSON schema as Ollama's `format` field (constrained decoding). Small local models (llama3.2 1b/3b) produce truncated or schema-echo JSON with prompt-only format instructions, so do not remove this.
- **`TicketAnalysis` is the LLM contract.** Its `@JsonPropertyDescription` texts and the `Category` / `Priority` enum values go into the generated schema and act as per-field instructions to the model. Changing field names, descriptions or enum constants changes model behaviour. It intentionally has no ticket id; the controller attaches the id (a random UUID) in `TicketAnalysisResponse`.
- **Priority rules live in two places:** the LLM system prompt (`TicketPrompts.SYSTEM`) and the hard-coded keyword rules in `fakeTicketAnalyser` (first match wins). Keep them in step when changing triage semantics. `CRITICAL` means the customer has lost money.
- **Error mapping (`GlobalExceptionHandler`, RFC 9457 `ProblemDetail`):** validation errors → 400 "Invalid ticket", unreadable JSON → 400 "Malformed request", `AnalysisFailedException` → 502 "Ticket analysis failed". The analyser converts Jackson parse failures (`tools.jackson.core.JacksonException`, which is Jackson 3) and null `category`/`priority` into `AnalysisFailedException`. Any other exception falls through to a default 500.
- Jackson 3 is used for runtime parsing (`tools.jackson.*`), while annotations still come from `com.fasterxml.jackson.annotation`.
- `Experiments/` holds unrelated learning scratch code (not part of the service).

## Known issues

- `logging.level.com.ticketai: DEBUG` targets the wrong package (should be `com.Rps.TicketAnalyser`), so analyser debug logs don't print.
- `management.endpoints.web.exposure` is mis-indented (not nested under `web`), so the actuator exposure setting is ignored.
- `GlobalExceptionHandler` uses `java.util.logging` with an SLF4J-style `{}` placeholder concatenated into the string; the rest of the code uses SLF4J.
- With `llama3.2:3b`, JSON shape is reliable but category accuracy is mixed (for example login → `TECHNICAL_ISSUE`, phone change → `LOGIN_ACCOUNT`).
