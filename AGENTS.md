# AGENTS.md

Instructions for coding agents working on **okor** (`dev.gateguardian.okor`). See [README.md](README.md) for user-facing usage and API contracts.

## Commands

Building requires OpenJDK 21.0.8+ (in the 21 line) or JDK 22+ for NullAway's JSpecify mode; compiled bytecode targets Java 21. Nix users can run `nix develop`. Use the bundled Gradle Wrapper:

```bash
./gradlew check                 # Unit tests and Spotless check
./gradlew build                 # Full build: check + jar, sourcesJar, javadocJar
./gradlew test --tests '*Name*' # Run a targeted JUnit 5 test class or method
./gradlew formatDiff            # Format Java lines changed vs. Git HEAD (Open Java Format)
./gradlew spotlessApply         # Format all Java main and test sources
./gradlew publishToMavenLocal   # Publish locally for downstream testing
```

## Layout

* `src/main/java/dev/gateguardian/okor/` — Public API (`Result`, `Either`, `Pair`, `Unit`, `Results`, `@NullMarked` `package-info.java`) and `src/main/java/module-info.java`.
* `src/test/java/dev/gateguardian/okor/` — JUnit 5 test suite.
* `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml` — Gradle build, version catalog, Error Prone + NullAway, Spotless, Javadoc, and Maven publishing.
* `.github/`, `release-please-config.json` — CI, Release Please, Dependabot, and templates.

## Behavioral Contracts

* **Sealed types & symmetry** — Keep `Result` (`Ok`, `Err`) and `Either` (`Left`, `Right`) exhaustive for `switch` pattern matching. Keep `Either` left/right methods symmetric, and match `mapBoth` / `fold` callback order to type-parameter order.
* **Nullability** — Package-level `@NullMarked` enforces non-null by default. Validate payloads on construction and callbacks eagerly on entry (even when the current branch skips them), invoke only the matching branch's callback, and reject `null` return values. `Results.fromNullable` accepts `@Nullable`.
* **Reuse & immutability** — Single-sided maps reuse `this` when skipping the current branch. Traversals and collectors return unmodifiable lists.
* **Short-circuiting, ordering & exceptions** — `Results.all` and `Results.mapUntilError` stop at the first `Err`. Collectors consume the full stream and preserve encounter order for parallel ordered streams. `catching` and `runCatching` catch only the declared exception type and its subtypes, keeping the return-value null check outside `try` so a `null` return throws `NullPointerException`.

## Workflow

* **Tests** — Cover matching, skipped, and `null` callback cases on branch operations (verify instance reuse with `assertSame`), plus fail-fast short-circuiting, parallel encounter order, and list unmodifiability where relevant.
* **Docs** — Keep [README.md](README.md) examples and tests in sync with public API changes.
* **Commits & releases** — Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`, `ci:`, `build:`). Do not manually edit `CHANGELOG.md` or `.release-please-manifest.json`; Release Please manages them.
* **Before finishing** — Run `./gradlew formatDiff` (or `./gradlew spotlessApply`) followed by `./gradlew build`.
