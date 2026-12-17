# Contributing

1. Fork, branch from `main`, keep PRs focused.
2. Run before pushing: `./gradlew :camera:test :app:testDebugUnitTest :app:lintDebug`
3. Camera access lives in `:camera` (pure Kotlin/JVM, no Android imports) and must have unit tests. Prefer an existing library over custom protocol code.
4. UI follows Material 3 Expressive: dynamic color, expressive motion, no hardcoded colors (the video
   surface's black is the exception). One package per screen under `ui/`, shared pieces in `ui/components`,
   all text in `strings.xml`. Diagnostics stay behind developer options.
5. Camera findings (model, firmware, captures) are welcome in `docs/PROTOCOL.md`.
