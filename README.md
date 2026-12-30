# okor

[![CI](https://github.com/gate-guardian/okor/actions/workflows/ci.yml/badge.svg)](https://github.com/gate-guardian/okor/actions/workflows/ci.yml)
[![Java 21+](https://img.shields.io/badge/Java-21%2B-orange?style=flat-square&logo=openjdk&logoColor=white)](#installation-and-building)
[![Zero Dependencies](https://img.shields.io/badge/dependencies-zero-brightgreen?style=flat-square)](#core-types)
[![JPMS](https://img.shields.io/badge/JPMS-dev.gateguardian.okor-blue?style=flat-square)](#installation-and-building)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache--2.0-lightgrey?style=flat-square)](LICENSE)

> **Sealed `Result` and `Either` types for Java 21+ — compose fallible operations, accumulate errors, and model symmetric choices with zero third-party runtime dependencies.**

[Core Types](#core-types) · [Quick Start](#quick-start) · [Branch Operations](#branch-operations) · [Composition and Streams](#composition-and-streams) · [Installation and Building](#installation-and-building)

---

## Core Types

| Use Case | Type | Construction |
| --- | --- | --- |
| Fallible operation | `Result<T, E>` | `Result.ok(value)`, `Result.err(error)` |
| Success with no return value | `Result<Unit, E>` | `Result.ok()` (carries `Unit.INSTANCE`) |
| Success with an optional value | `Result<Optional<T>, E>` | `Result.ok(Optional.empty())` |
| Two equally valid alternatives | `Either<L, R>` | `Either.left(value)`, `Either.right(value)` |
| Two values held together | `Pair<A, B>` | `Pair.of(first, second)` |

* **Exhaustive pattern matching** — `Result` and `Either` are sealed interfaces with public nested records (`Ok`, `Err`, `Left`, `Right`) for exhaustive `switch` expressions.
* **Non-null by construction** — All branch payloads and `Pair` components reject `null` at construction time.
* **Nullable & `Optional` interop** — Bridge potentially absent values with `Results.fromNullable(value, errorSupplier)` or `Results.fromOptional(optional, errorSupplier)`. The error supplier runs only when the value is absent.

---

## Quick Start

### Parsing and Validating Ports

`Results.catching` turns a parsing exception into `Err`, and `ensure` validates only successful values—invoking its error factory only when validation fails.

```java
import dev.gateguardian.okor.Result;
import dev.gateguardian.okor.Results;
import java.util.List;

final class Ports {
    static Result<Integer, String> parsePort(String input) {
        return Results.catching(NumberFormatException.class, () -> Integer.parseInt(input.strip()))
                .mapErr(e -> "invalid port: " + input)
                .ensure(port -> port > 0 && port <= 65_535, port -> "port out of range: " + port);
    }

    public static void main(String[] args) {
        var inputs = List.of("80", "bad", "70000", "443");
        var ports = inputs.stream().map(Ports::parsePort).collect(Results.toPartition());
        System.out.println(ports.values()); // [80, 443]
        System.out.println(ports.errors()); // [invalid port: bad, port out of range: 70000]
    }
}
```

The example above parses every input. To fail fast on the first error, use `Results.mapUntilError(inputs, Ports::parsePort)`, which stops at `"bad"`.

* `Results.catching` and `Results.runCatching` capture only the declared exception type and its subtypes; all other exceptions and `Error`s propagate untouched.
* If the `catching` supplier returns `null`, it always throws `NullPointerException`.
* For `void` actions, `Results.runCatching(IOException.class, writer::flush)` returns `Result<Unit, IOException>`.

### Handling Two Config Sources

Use `Either` to represent inline text on the left and a file path on the right. `mapBoth` preserves the current branch, while `flatMapLeft` lets `@`-prefixed text switch to the file branch.

```java
import dev.gateguardian.okor.Either;
import java.nio.file.Path;

final class Sources {
    static Either<String, Path> resolve(Either<String, String> raw) {
        return raw.mapBoth(String::strip, Path::of)
                .flatMapLeft(text -> text.startsWith("@")
                        ? Either.right(Path.of(text.substring(1)))
                        : Either.left(text));
    }
}
```

```java
Sources.resolve(Either.left("@app.conf")).inspectRight(System.out::println);
// prints: app.conf
```

---

## Branch Operations

| Operation | `Result<T, E>` | `Either<L, R>` |
| --- | --- | --- |
| Test branch (optional predicate) | `isOk`, `isErr` | `isLeft`, `isRight` |
| Transform one side, keep branch | `map`, `mapErr` | `mapLeft`, `mapRight` |
| Transform one side, may switch branch | `flatMap`, `flatMapErr` | `flatMapLeft`, `flatMapRight` |
| Run side effect, return `this` | `inspect`, `inspectErr` | `inspectLeft`, `inspectRight` |
| Extract as `Optional` | `okOptional`, `errOptional` | `leftOptional`, `rightOptional` |

The no-arg `isOk()`, `isErr()`, `isLeft()`, and `isRight()` methods test only the branch. When given a predicate, they evaluate it only if the branch matches and return `false` otherwise:

| Condition | Expression |
| --- | --- |
| Parsed port succeeded and equals 443 | `result.isOk(port -> port == 443)` |
| Port parsing failed with a format error | `result.isErr(error -> error.startsWith("invalid port"))` |
| Config source is blank inline text | `source.isLeft(String::isBlank)` |
| Config source is an absolute path | `source.isRight(Path::isAbsolute)` |

All callbacks are checked for `null` eagerly on entry, while only the matching branch invokes its callback. `mapBoth` transforms both type parameters while preserving the branch, and `fold` reduces both branches to a single return type—both accept callbacks in type-parameter order.

* **Fallbacks** — Use `orElse(fallback)` for an existing fallback value, or `orElseMap(mapper)` to compute one lazily on failure:
  ```java
  parsePort("bad").map(p -> "localhost:" + p).orElseMap(error -> "unavailable (" + error + ")");
  ```
* **Unwrapping** — `orElseThrow(exceptionMapper)` maps an error to a caller-supplied exception. `expect(message)` asserts success and throws `IllegalStateException` on failure, preserving a `Throwable` error as the cause.
* **Conversions** — `Result.stream()` yields a single-element stream on `Ok` or an empty stream on `Err`. `Result.toEither()` maps `Ok` to `Right` and `Err` to `Left`; `Results.fromEither(either)` reverses the conversion from `Either<L, R>` to `Result<R, L>`.

---

## Composition and Streams

* **Flattening** — `Results.flatten(nested)` unwraps one layer of `Result<Result<T, E>, E>`, returning the inner result on `Ok` or the outer error unchanged on `Err`. For a `Result<String, String> input`, `Results.flatten(input.map(Ports::parsePort))` simplifies to `input.flatMap(Ports::parsePort)`.
* **Combining independent results** — `Results.zip` and `Results.zipOrAccumulate` combine two or three independent results whose error types share a common supertype. Arguments are evaluated before the call, and the combiner runs only when all inputs succeed. `zip` returns the first error in argument order; `zipOrAccumulate` collects all errors in argument order.
* **Fail-fast traversal** — `Results.all(results)` turns an `Iterable<Result<T, E>>` into `Result<List<T>, E>`. Use `Results.mapUntilError(inputs, mapper)` to map elements lazily. Both stop at the first `Err` and return `Ok([])` for empty input.
* **Stream collectors** — Collectors consume the entire stream, preserve encounter order even for parallel ordered streams, and return unmodifiable list snapshots (as do traversal methods):

| Collector | All `Ok` | Contains `Err` |
| --- | --- | --- |
| `Results.toListOrFirstError()` | `Ok(values)` | First `Err` |
| `Results.toListOrAllErrors()` | `Ok(values)` | `Err(errors)` |
| `Results.toPartition()` | `Partition(values, [])` | `Partition(values, errors)` |

---

## Installation and Building

Add the repository and dependency to your `build.gradle.kts`:

<!-- x-release-please-start-version -->
```kotlin
repositories {
    maven("https://repo.morphismmc.net/releases")
}

dependencies {
    implementation("dev.gateguardian:okor:1.1.0")
}
```
<!-- x-release-please-end-version -->

When using JPMS, add the module requirement to `module-info.java`:

```java
requires dev.gateguardian.okor;
```

### Building from Source

> [!NOTE]
> Builds run Error Prone and NullAway in [JSpecify mode](https://github.com/apache/nullaway/wiki/JSpecify-Support#supported-jdk-versions), which requires **OpenJDK 21.0.8+** (in the 21 line) or **JDK 22+**. Published bytecode still targets **Java 21**.

Build and publish to your local Maven repository from the repository root (Nix users can run `nix develop` first):

```bash
./gradlew build publishToMavenLocal
```

---

## Contributing and License

* Contribution workflow and pull request guidelines live in [CONTRIBUTING.md](CONTRIBUTING.md).
* Maintainer conventions and coding-agent instructions live in [AGENTS.md](AGENTS.md).
* Licensed under the [Apache License 2.0](LICENSE).
