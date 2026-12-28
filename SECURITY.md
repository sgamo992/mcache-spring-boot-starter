# Security Policy

## Supported versions

Security fixes are released for the latest minor version only.

| Version | Supported |
|---|---|
| 1.0.x | Yes |
| < 1.0 | No |

## Reporting a vulnerability

**Do not open a public issue, pull request or discussion for a security problem.**

Report it privately through GitHub:
[Security → Report a vulnerability](https://github.com/sgamo992/mcache-spring-boot-starter/security/advisories/new).
Include:

- the library version, Spring Boot and Java versions;
- the configuration involved (`mcache.*` properties, custom beans);
- steps to reproduce, or a proof of concept;
- the impact you expect.

This is a project maintained in spare time, so response times are best effort:

- acknowledgement within 7 days;
- a first assessment within 14 days;
- a fix or mitigation as soon as possible after the problem is confirmed, followed by a GitHub
  security advisory that credits the reporter, unless they prefer to stay anonymous.

## Deserialization of cached values

Cached values are stored in Redis as JSON together with the name of their Java class, and the class
is instantiated when the value is read back. Treat the Redis instance as a **trusted** component:
anyone who can write to it can choose which classes the application instantiates.

- Set `mcache.redis.allowed-packages` to the packages of your cached types. Classes in `java.lang`,
  `java.util`, `java.time` and `java.math`, and arrays, are always allowed; every other class is
  rejected.
- When the property is empty, **every class is accepted** and a warning is logged at startup. This is
  convenient during development but must not be used in production, especially when other systems
  can write to the same Redis instance.
- Protect Redis itself: require authentication, enable TLS (`spring.data.redis.ssl.enabled`) and do
  not expose it to untrusted networks.

Reports about deserialization of classes that `mcache.redis.allowed-packages` should have rejected
are in scope. Problems that require write access to Redis with the property left empty are a known
consequence of that configuration.
