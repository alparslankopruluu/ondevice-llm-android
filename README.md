# On-device LLM for Android

An open-source Android assistant kit that runs language models locally and routes each turn between **on-device** and **cloud** backends.

Google's [AI Edge Gallery](https://github.com/google-ai-edge/gallery) already demonstrates chat, model download, and benchmarks. This repository focuses on a clean, testable architecture and an explicit routing policy: a turn stays on-device only when the prompt **plus reserved output tokens** fit in the local context window.

On-device inference will use [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM), Google's recommended successor to the deprecated MediaPipe LLM Inference API. This first PR ships the module skeleton, a streaming `LlmEngine` interface, a deterministic fake engine, and the routing policy. It does **not** ship LiteRT-LM native binaries or measured performance numbers.

## Goals

- Keep generation behind a small `LlmEngine` interface that streams Kotlin `Flow` events and honors coroutine cancellation.
- Make routing a pure function of token counts, context limits, and backend availability.
- Keep JVM modules free of Android types so policy and engine contracts can be unit-tested with `runTest` and virtual time.
- Add LiteRT-LM, safe model download, cloud fallback, and UI in later PRs without rewriting the core contracts.

## Architecture

```mermaid
flowchart LR
  App[":app"] --> Chat[":feature:chat"]
  Chat --> Inference[":core:inference"]
  Chat --> Model[":core:model"]
  Inference --> Model
  App --> Inference
  App --> Model

  Coordinator[ChatTurnCoordinator] --> Policy[RoutingPolicy]
  Policy -->|prompt + reserved output fits| OnDevice[LlmEngine on-device]
  Policy -->|overflow or local unavailable| Cloud[LlmEngine cloud]
  OnDevice -.-> LiteRT["LiteRT-LM adapter - later PR"]
  Cloud -.-> CloudApi["Cloud client - later PR"]
  Fake[FakeLlmEngine] --> OnDevice
  Fake --> Cloud
```

`ChatTurnCoordinator` estimates tokens, asks `RoutingPolicy.decide`, then collects the chosen engine's `Flow`. Cancelling the collector cancels generation. A future LiteRT-LM adapter must map that cancellation onto `Conversation.cancel()` and must not leak LiteRT types through `LlmEngine`.

### Routing rule

```
requiredTokens = promptTokens + reservedOutputTokens
on-device eligible iff onDeviceAvailable && requiredTokens <= onDeviceContextLimit
```

If the prompt fits but the reserved completion would overflow the local window, the policy selects cloud when cloud is available. Token counts currently come from `ApproximateTokenEstimator` (`ceil(codePoints / 4)` plus a fixed per-message overhead). That heuristic is for deterministic tests; it is not a model tokenizer and is not a performance claim.

## Module map

| Module | Type | Responsibility |
| --- | --- | --- |
| `:app` | Android application | Process wiring, placeholder Compose screen |
| `:core:model` | Kotlin/JVM | Chat messages, generation events, routing types |
| `:core:inference` | Kotlin/JVM | `LlmEngine`, `FakeLlmEngine`, `RoutingPolicy`, token estimator |
| `:feature:chat` | Android library | `ChatTurnCoordinator` (UI arrives in the next PR) |
| `build-logic` | Included build | Convention plugins and shared SDK/Java versions |

## Build

Requirements: JDK 17 or newer, Android SDK Platform 37.2, Build-Tools 36.

```bash
./gradlew assembleDebug test lint
```

JVM unit tests for routing, the fake engine, and chat coordination do not need a device or emulator.

## Roadmap

1. **This PR** — multi-module skeleton, `LlmEngine`, fake engine, routing policy, CI.
2. **Compose chat UI** — message list, streaming tokens, cancel in-flight turns.
3. **LiteRT-LM engine + model download** — `.litertlm` load path; download to `.part`, HTTP Range resume, SHA-256 verification, atomic move into place.
4. **Cloud fallback** — real cloud `LlmEngine` behind the same interface, still gated by `RoutingPolicy`.
5. **Benchmark screen** — on-device vs cloud latency and token pacing, with measured numbers only.

## License

[MIT](LICENSE)
