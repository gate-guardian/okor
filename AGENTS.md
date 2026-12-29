# AGENTS.md

Coding-agent instructions for **okor** (`dev.gateguardian.okor`) — sealed `Result` and `Either` types for Java 21+ with zero third-party runtime dependencies. See [README.md](README.md) for user-facing usage and API contracts.

## Commands

Requires OpenJDK 21.0.8+ (in the 21 line) or JDK 22+ for NullAway's JSpecify mode (compiled bytecode still targets Java 21). Nix users can enter the dev shell with `nix develop`. Always use the repository's Gradle Wrapper:

```bash
./gradlew check                 # Unit tests, Spotless check, and zero-dep POM check
./gradlew build                 # Full build: check + jar, sourcesJar, javadocJar
./gradlew test --tests '*Name*' # Run a targeted JUnit 5 test class or method
./gradlew formatDiff            # Format Java lines changed vs. Git HEAD (Open Java Format)
./gradlew spotlessApply         # Format all Java main and test sources
./gradlew publishToMavenLocal   # Publish locally for downstream testing
```

## Repository Map

* `src/main/java/module-info.java` — JPMS module `dev.gateguardian.okor` (`requires static org.jspecify`, exports `dev.gateguardian.okor` only).
* `src/main/java/dev/gateguardian/okor/` — Public API (`Result`, `Either`, `Pair`, `Unit`, `Results`, `@NullMarked` `package-info.java`).
* `src/test/java/dev/gateguardian/okor/` — JUnit 5 test suite.
* `build.gradle.kts`, `gradle.properties` — Gradle build, Error Prone + NullAway, Spotless, Javadoc `-Werror`, Maven POM, and `checkPomZeroDependencies`.
* `.github/` & `release-please-config.json` — CI, Release Please, Dependabot, and issue/PR templates.

## Architecture and Invariants

* **Types & sealed hierarchy** — `Result<T, E>` models success/failure; `Either<L, R>` models two symmetric alternatives; `Pair<A, B>` holds two values. Preserve sealed interfaces, public nested records (`Ok`, `Err`, `Left`, `Right`), and static factories for exhaustive `switch` pattern matching.
* **API placement & symmetry** — Keep single-value branch operations on `Result` and `Either`. Put multi-result combinators, traversals, collectors, and exception/null/optional bridges in `Results`. Keep `Either`'s left and right APIs symmetric, and match `mapBoth` / `fold` callback order to type-parameter order.
* **Nullability** — Package-level `@NullMarked` enforces non-null by default. Validate payloads in constructors and validate all callbacks eagerly at method entry even when the current branch skips them. Invoke only the matching branch's callback and enforce non-null on its return value. `Results.fromNullable` explicitly accepts `@Nullable`.
* **Instance reuse** — Reuse `this` when a single-sided mapping skips the current branch. Because each branch stores only the unchanged side, changing the unused type parameter via a narrow internal `@SuppressWarnings("unchecked")` helper is safe; keep unchecked casts as tightly scoped as possible. `Result.ok()` reuses a shared `Ok` carrying `Unit.INSTANCE`.
* **Composition & collectors** — `Results.flatten` delegates to `flatMap` and removes one layer. `all` and `mapUntilError` short-circuit and return the first `Err` instance immediately. `zip` reuses the first error in argument order; `zipOrAccumulate` preserves error order. Collectors consume the full stream, preserve encounter order even for parallel ordered streams, release buffered values on first error in `FirstErrorAcc` / `AllErrorsAcc` (while `PartitionAcc` keeps both), and return unmodifiable snapshots via `List.copyOf`.
* **Exception capture** — `catching` and `runCatching` catch only the declared exception type and its subtypes; all other exceptions and `Error`s propagate untouched. Keep the return-value null check outside the `try` block so a `null` return always throws `NullPointerException` rather than becoming an `Err`.

## Boundaries (Do Not)

* Do **not** add runtime dependencies; `jspecify` must stay `compileOnly` + `requires static`, and `checkPomZeroDependencies` must pass.
* Do **not** add `@SuppressWarnings("NullAway")` or suppress Error Prone warnings in `src/main/`. Limit `@SuppressWarnings("NullAway")` to individual test methods that intentionally violate nullability contracts.
* Do **not** weaken compiler/Javadoc flags (`-Xlint:all -Werror`, Javadoc `Xdoclint:all,-missing` + `Werror`, NullAway `JSpecifyMode`).
* Do **not** export additional packages from `module-info.java` or expose non-sealed/mutable public state.
* Do **not** edit `CHANGELOG.md` or `.release-please-manifest.json` manually; Release Please manages them.

## Testing, Formatting, and Git

* **Tests** — Cover matching, skipped, and `null` callback cases on every branch operation; verify instance reuse with `assertSame`. Verify fail-fast short-circuiting on traversals, encounter order under parallel streams on collectors, and unmodifiability on all returned lists.
* **Sync docs** — Update [README.md](README.md) examples and tests in the same change whenever modifying public APIs.
* **Commits** — Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`, `ci:`, `build:`; append `!` or `BREAKING CHANGE:` for breaking changes) so Release Please computes versions and changelogs accurately.
* **Before finishing** — Run `./gradlew formatDiff` (or `./gradlew spotlessApply`) followed by `./gradlew build` and verify a clean pass.
