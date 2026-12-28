# Contributing

Thanks for your interest in improving mcache-spring-boot-starter. Bug reports, documentation fixes
and pull requests are all welcome.

By participating you agree to follow the [Code of Conduct](CODE_OF_CONDUCT.md). Security
vulnerabilities must not be reported in public issues: see [SECURITY.md](SECURITY.md).

## Before you start

- **Bugs and small fixes:** open an issue or go straight to a pull request.
- **New features or behaviour changes:** open an issue first to discuss the idea, so no work is
  wasted on a change that does not fit the library.

## Requirements

- JDK 21 or later
- Docker, to run the integration tests against a real Redis (optional: without Docker those tests
  are skipped)

Maven is not needed: the project ships with the Maven Wrapper.

## Build and test

```bash
./mvnw verify
```

This runs the unit tests (`*Test.java`), the integration tests (`*IT.java`, with Testcontainers),
the coverage check (80% lines, 70% branches) and the Javadoc build, which fails on any warning.
A pull request must pass it. Run it with Docker available when your change touches Redis behaviour.

## Code conventions

- **Lombok** for getters, setters, constructors and loggers (`@Getter`, `@Setter`,
  `@RequiredArgsConstructor`, `@Slf4j`, ...); do not write them by hand.
- **Logging** through `@Slf4j` only.
- **One top-level class per file**, no inner or nested classes.
- **Every bean** registered by an auto-configuration is guarded with `@ConditionalOnMissingBean`,
  so applications can replace it.
- **Javadoc** on every class and every public method, describing parameters and return value.
  Describe the current behaviour: no dates, change history or ticket references.
- Use `var` for local variables when the type is clear from the right-hand side.
- Prefer streams, lambdas and method references to loops for transformations and searches.
- Files use UTF-8 and LF line endings (enforced by `.gitattributes` and `.editorconfig`).
- Test names follow `method_condition_expectedResult`.

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/):

```
<type>: <short summary in lower case>
```

Common types: `feat`, `fix`, `docs`, `test`, `build`, `ci`, `refactor`, `chore`. Mark breaking
changes with `!` after the type (`feat!: ...`) and explain them in the commit body.

## Pull requests

1. Fork the repository and create a branch from `main`.
2. Make your change with tests that cover it.
3. Update the [README](README.md) when the change affects users, and add an entry under
   `## [Unreleased]` in the [CHANGELOG](CHANGELOG.md).
4. Run `./mvnw verify`.
5. Open the pull request and fill in the template.

Keep each pull request focused on one change: it is easier to review and to revert.

## License

By contributing you agree that your contributions are licensed under the
[Apache License 2.0](LICENSE), like the rest of the project.
