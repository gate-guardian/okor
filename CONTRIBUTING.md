# Contributing to okor

Thanks for contributing to **okor**. See [AGENTS.md](AGENTS.md) for behavioral contracts and coding-agent notes.

## Prerequisites

* **JDK**: OpenJDK 21.0.8+ (in the 21 line) or JDK 22+ is required to build with NullAway's JSpecify mode. Compiled bytecode targets Java 21.
* **Nix (optional)**: Run `nix develop` for a preconfigured JDK 21 shell.
* Invoke Gradle via the bundled wrapper (`./gradlew`).

## Local Workflow

```bash
./gradlew formatDiff     # Format Java lines changed vs. Git HEAD
./gradlew spotlessApply  # Format all Java sources and tests
./gradlew build          # Run tests, Spotless check, Javadoc, and package JARs
```

## Commits and Releases

Use [Conventional Commits](https://www.conventionalcommits.org/) for commits and PR titles (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`, `ci:`, `build:`; append `!` or `BREAKING CHANGE:` for breaking changes). Release Please automates version bumps, `CHANGELOG.md`, and releases from commits merged to `main`.

## Pull Requests

1. Fork the repository and create a branch from `main`.
2. Keep changes focused, with matching tests and [README.md](README.md) updates when public APIs change.
3. Run `./gradlew formatDiff` and `./gradlew build` before opening a PR.
