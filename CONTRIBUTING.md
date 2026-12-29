# Contributing to okor

Thanks for considering contributing to **okor**. This guide covers local setup, code standards, and the pull request workflow. For detailed architecture invariants and agent instructions, see [AGENTS.md](AGENTS.md).

## Prerequisites

* **JDK**: OpenJDK **21.0.8+** (in the 21 line) or **JDK 22+** is required to build with NullAway's JSpecify mode. Compiled bytecode targets Java 21.
* **Nix (optional)**: Run `nix develop` to enter a shell with a compatible JDK 21.
* Always invoke Gradle through the bundled wrapper (`./gradlew`).

## Local Workflow

```bash
# Format only lines changed since Git HEAD
./gradlew formatDiff

# Format all Java sources and tests
./gradlew spotlessApply

# Run tests, Spotless check, zero-dependency POM check, and package JARs
./gradlew build
```

## Design Expectations

* **Zero third-party runtime dependencies** — `jspecify` stays `compileOnly` / `requires static`, and `checkPomZeroDependencies` must pass.
* **Strict null safety and compiler checks** — Keep `-Xlint:all -Werror`, Javadoc `-Werror`, Error Prone, and NullAway clean without adding `@SuppressWarnings("NullAway")` in `src/main/`.
* **Small, cohesive API** — Open an issue before proposing new public types or methods so the design can be discussed upfront.
* **Tests and docs** — Cover matching, skipped, and `null` callback cases for branch methods, verify instance reuse with `assertSame`, and update [README.md](README.md) when public APIs change.

## Commits and Releases

Use [Conventional Commits](https://www.conventionalcommits.org/) for commit messages and PR titles (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`, `ci:`, `build:`; use `!` or `BREAKING CHANGE:` for breaking changes). Releases and `CHANGELOG.md` are automated by Release Please from commits merged to `main`.

## Pull Requests

1. Fork the repository and create a branch from `main`.
2. Keep changes focused and well-tested.
3. Run `./gradlew formatDiff` and `./gradlew build` before opening a PR.
4. Fill out the pull request checklist.
