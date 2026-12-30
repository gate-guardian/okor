# Contributing to okor

## Prerequisites

The Gradle toolchain uses **OpenJDK 21**. Install 21.0.8 or a later 21.x update for [NullAway's JSpecify mode](https://github.com/apache/nullaway/wiki/JSpecify-Support#supported-jdk-versions), or run `nix develop` for a preconfigured shell.

## Local Workflow

Use the bundled Gradle Wrapper. Before opening a pull request, run both commands.

```bash
./gradlew formatDiff  # Format changed Java lines relative to HEAD
./gradlew build       # Run tests and Spotless, generate Javadoc and package JARs
```

Use `./gradlew test --tests '*ResultTest'` for a single test class, `./gradlew spotlessApply` to format all Java files, or `./gradlew publishToMavenLocal` to try the library in another project.

## Pull Requests

1. Branch from `main` in your fork.
2. Follow the [API contracts](AGENTS.md#behavioral-contracts) and update tests and [examples](README.md) for public API changes.
3. Use [Conventional Commits](https://www.conventionalcommits.org/) for commits and PR titles. Mark breaking changes with `!` or a `BREAKING CHANGE:` footer.

Release Please manages versions, `CHANGELOG.md`, and releases from `main`.
