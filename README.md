# okor

[![CI](https://github.com/gate-guardian/okor/actions/workflows/ci.yml/badge.svg)](https://github.com/gate-guardian/okor/actions/workflows/ci.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

Use `Result<T, E>` for success or failure and `Either<L, R>` for two equally valid alternatives. Requires Java 21+.

## Installation

<!-- x-release-please-start-version -->
**Gradle** (`build.gradle.kts`)

```kotlin
repositories {
    maven("https://repo.morphismmc.net/releases")
}

dependencies {
    implementation("dev.gateguardian:okor:1.0.0")
}
```

**Maven** (`pom.xml`)

```xml
<repositories>
    <repository>
        <id>morphismmc-releases</id>
        <url>https://repo.morphismmc.net/releases</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>dev.gateguardian</groupId>
        <artifactId>okor</artifactId>
        <version>1.0.0</version>
    </dependency>
</dependencies>
```
<!-- x-release-please-end-version -->

If you use JPMS, add `requires dev.gateguardian.okor;` to `module-info.java`.

## Quick Start

### Parsing and validating ports

`catching` handles malformed numbers. `ensure` checks the range only after parsing succeeds and builds an error only for an invalid port.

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

`toPartition()` processes every input. To stop at `"bad"`, use `Results.mapUntilError(inputs, Ports::parsePort)`.

### Handling two config sources

The left branch holds inline text and the right branch holds a path. A leading `@` turns inline text into a path.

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

`Sources.resolve(Either.left("@app.conf")).inspectRight(System.out::println)` prints `app.conf`.

## Types

| Use case | Type | Construction |
| --- | --- | --- |
| Success or failure | `Result<T, E>` | `Result.ok(value)`, `Result.err(error)` |
| Success without a value | `Result<Unit, E>` | `Result.ok()` (`Unit.INSTANCE`) |
| Success with an optional value | `Result<Optional<T>, E>` | `Result.ok(Optional.empty())` |
| Two symmetric alternatives | `Either<L, R>` | `Either.left(value)`, `Either.right(value)` |
| Two values together | `Pair<A, B>` | `Pair.of(first, second)` |

`Result` and `Either` are sealed. Their public records (`Ok`, `Err`, `Left`, `Right`) support exhaustive `switch` expressions. Branch payloads and `Pair` components must be non-null.

Use `Pair.swap()`, `mapFirst`, or `mapSecond` to transform a pair. `toMapEntry()` returns an immutable entry.

## Operations

### Creating and bridging

* `Results.fromNullable(value, errorSupplier)` and `Results.fromOptional(optional, errorSupplier)` call the supplier only for a missing value.
* `Results.catching(type, supplier)` and `Results.runCatching(type, action)` capture only exceptions of the given type or its subtypes. Other exceptions and `Error`s propagate unchanged. A supplier returning `null` always throws `NullPointerException`. For a `void` operation, `Results.runCatching(IOException.class, writer::flush)` returns `Result<Unit, IOException>`.
* `Result.toEither()` maps `Ok` to `Right` and `Err` to `Left`. `Results.fromEither(either)` reverses this mapping.

### Transforming and inspecting

Callbacks are checked for `null` on entry. Only the matching callback runs, and any value it returns must be non-null.

| Operation | `Result<T, E>` | `Either<L, R>` |
| --- | --- | --- |
| Test branch (with optional predicate) | `isOk`, `isErr` | `isLeft`, `isRight` |
| Map one side, keeping the branch | `map`, `mapErr` | `mapLeft`, `mapRight` |
| Map one side, possibly switching branches | `flatMap`, `flatMapErr` | `flatMapLeft`, `flatMapRight` |
| Transform both types, keeping the branch | `mapBoth(onOk, onErr)` | `mapBoth(onLeft, onRight)` |
| Reduce to one value | `fold(onOk, onErr)` | `fold(onLeft, onRight)` |
| Run a side effect, returning `this` | `inspect`, `inspectErr` | `inspectLeft`, `inspectRight` |
| Extract as `Optional` | `okOptional`, `errOptional` | `leftOptional`, `rightOptional` |

For example, `result.isOk()` tests for success. `result.isOk(port -> port == 443)` also checks the port and returns `false` on failure. Single-sided maps return the original instance when skipped. `Either.swap()` exchanges left and right.

### Extracting values

* `orElse(fallback)` takes a precomputed value. `orElseMap(mapper)` computes it only on `Err`.
* `orElseThrow(exceptionMapper)` throws the mapped exception on failure. `expect(message)` throws `IllegalStateException` and retains a `Throwable` error as its cause.
* `Result.stream()` yields the success value or an empty stream.

## Combining and Collecting

### Flattening and zipping

* `Results.flatten(nested)` unwraps `Result<Result<T, E>, E>` to the inner result or the original outer `Err`.
* `Results.zip` and `Results.zipOrAccumulate` combine two or three results whose error types share a common supertype. Java evaluates every argument, but the combiner runs only if all succeed. `zip` returns the first error. `zipOrAccumulate` collects all errors in argument order.

### Traversals and stream collectors

All returned lists are unmodifiable snapshots in encounter order, including for ordered parallel streams.

| Operation | Reads | All `Ok` or empty | Has `Err` |
| --- | --- | --- | --- |
| `Results.all(results)` | Results up to the first error | `Ok(values)` | First `Err` |
| `Results.mapUntilError(inputs, mapper)` | Inputs up to the first error | `Ok(values)` | First `Err` |
| `Results.toListOrFirstError()` | Full stream | `Ok(values)` | First `Err` |
| `Results.toListOrAllErrors()` | Full stream | `Ok(values)` | `Err(errors)` |
| `Results.toPartition()` | Full stream | `Partition(values, [])` | `Partition(values, errors)` |

## Building

Run `./gradlew build` with the [JDK 21 toolchain](CONTRIBUTING.md#prerequisites). See [CONTRIBUTING.md](CONTRIBUTING.md) for local publishing and pull requests, and [AGENTS.md](AGENTS.md) for API contracts.

## License

[Apache License 2.0](LICENSE)
