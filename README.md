# okor

[![CI](https://github.com/gate-guardian/okor/actions/workflows/ci.yml/badge.svg)](https://github.com/gate-guardian/okor/actions/workflows/ci.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

`Result` and `Either` for Java 21+.

## Installation

<!-- x-release-please-start-version -->
Gradle (`build.gradle.kts`):

```kotlin
repositories {
    maven("https://repo.morphismmc.net/releases")
}

dependencies {
    implementation("dev.gateguardian:okor:1.0.0")
}
```

Maven (`pom.xml`):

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

`Results.catching` turns a declared exception into an `Err`. `ensure` checks only `Ok` values and invokes its error factory only when validation fails.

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

The example above parses every input. To stop at the first error instead, use `Results.mapUntilError(inputs, Ports::parsePort)`, which stops at `"bad"`.

### Handling two config sources

Here `Either` holds inline text on the left and a file path on the right. `mapBoth` preserves the branch, while `flatMapLeft` switches `@`-prefixed text to a file path on the right.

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

`Result` and `Either` are sealed interfaces with public nested records (`Ok`, `Err`, `Left`, `Right`) for exhaustive `switch` pattern matching. All branch payloads and `Pair` fields reject `null` on construction.

## Operations

### Creating and bridging

* `Results.fromNullable(value, errorSupplier)` and `Results.fromOptional(optional, errorSupplier)` convert potentially absent values into a `Result`. The error supplier runs only when the value is absent.
* `Results.catching(exceptionType, supplier)` and `Results.runCatching(exceptionType, action)` catch only the declared exception type and its subtypes; all other exceptions and `Error`s propagate untouched. Returning `null` from a `catching` supplier always throws `NullPointerException`. For `void` operations, `Results.runCatching(IOException.class, writer::flush)` returns `Result<Unit, IOException>`.
* `Result.toEither()` maps `Ok` to `Right` and `Err` to `Left`. `Results.fromEither(either)` converts `Either<L, R>` back to `Result<R, L>`.

### Transforming and inspecting

| Operation | `Result<T, E>` | `Either<L, R>` |
| --- | --- | --- |
| Test branch (with optional predicate) | `isOk`, `isErr` | `isLeft`, `isRight` |
| Map one side, keeping the branch | `map`, `mapErr` | `mapLeft`, `mapRight` |
| Map one side, possibly switching branches | `flatMap`, `flatMapErr` | `flatMapLeft`, `flatMapRight` |
| Run a side effect, returning `this` | `inspect`, `inspectErr` | `inspectLeft`, `inspectRight` |
| Extract as `Optional` | `okOptional`, `errOptional` | `leftOptional`, `rightOptional` |

The zero-arg `isOk()`, `isErr()`, `isLeft()`, and `isRight()` methods test only the branch. When passed a predicate, they evaluate it only on the matching branch and return `false` otherwise:

| Check | Code |
| --- | --- |
| Succeeded with port 443 | `result.isOk(port -> port == 443)` |
| Failed with a format error | `result.isErr(error -> error.startsWith("invalid port"))` |
| Inline text is blank | `source.isLeft(String::isBlank)` |
| File path is absolute | `source.isRight(Path::isAbsolute)` |

Callbacks are checked for `null` on entry, and only the matching branch runs its callback. `mapBoth` transforms both type parameters while keeping the branch, and `fold` reduces both branches to a single type. Both take callbacks in type-parameter order.

### Extracting values

* `orElse(fallback)` returns a precomputed fallback. `orElseMap(mapper)` computes the fallback only on `Err`, e.g. `parsePort("bad").map(p -> "localhost:" + p).orElseMap(e -> "unavailable (" + e + ")")`.
* `orElseThrow(exceptionMapper)` maps an error to a caller-chosen exception. `expect(message)` throws `IllegalStateException` on failure and preserves a `Throwable` error as its cause.
* `Result.stream()` produces a one-element stream on `Ok` or an empty stream on `Err`.

## Combining and Collecting

### Flattening and zipping

* `Results.flatten(nested)` unwraps one layer of `Result<Result<T, E>, E>`, returning the inner result on `Ok` or the outer `Err` as-is. For `Result<String, String> input`, `Results.flatten(input.map(Ports::parsePort))` is equivalent to `input.flatMap(Ports::parsePort)`.
* `Results.zip` and `Results.zipOrAccumulate` combine two or three independent results whose error types share a common supertype. All arguments are evaluated upfront, and the combiner runs only if every input is `Ok`. `zip` returns the first error in argument order; `zipOrAccumulate` collects all errors in argument order.

### Traversals and stream collectors

`Results.all(results)` turns an `Iterable<Result<T, E>>` into `Result<List<T>, E>`. `Results.mapUntilError(inputs, mapper)` maps elements lazily. Both stop at the first `Err` and return `Ok([])` on empty input.

Stream collectors consume the full stream, preserve encounter order even for parallel ordered streams, and return unmodifiable list snapshots (as do `all` and `mapUntilError`):

| Collector | All `Ok` | Has `Err` |
| --- | --- | --- |
| `Results.toListOrFirstError()` | `Ok(values)` | First `Err` |
| `Results.toListOrAllErrors()` | `Ok(values)` | `Err(errors)` |
| `Results.toPartition()` | `Partition(values, [])` | `Partition(values, errors)` |

## Building

Building runs Error Prone and NullAway in [JSpecify mode](https://github.com/apache/nullaway/wiki/JSpecify-Support#supported-jdk-versions), which requires OpenJDK 21.0.8+ (in the 21 line) or JDK 22+. Compiled bytecode still targets Java 21. Nix users can run `nix develop` first.

```bash
./gradlew build publishToMavenLocal
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the pull request workflow and [AGENTS.md](AGENTS.md) for design invariants and coding-agent conventions.

## License

[Apache License 2.0](LICENSE)
