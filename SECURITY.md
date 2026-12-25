# Security Policy

## Supported Versions

| Version | Supported |
|---|---|
| `0.1.x` | Yes |

## Reporting a Vulnerability

Please **do not open public GitHub issues** for suspected security vulnerabilities (such as SQL injection, credential leakage, or non-read-only query execution).

1. Report privately via **GitHub Private Vulnerability Reporting** (`Security` tab -> `Report a vulnerability`) on `https://github.com/xi11a/rowguard-jpa`.
2. As a fallback contact, email **Nivash Chandran** at `nivash@email.com` with steps to reproduce and affected versions.

You can expect an acknowledgment within 72 hours and a coordinated fix/advisory timeline before public disclosure.

## Security Model Notes

- `rowguard-jpa` connects in read-only mode (`setReadOnly(true)`, `SET TRANSACTION READ ONLY`, always rolls back) and rejects non-`SELECT` queries in `SqlGuard`.
- No telemetry or outbound network connections are made besides the user-configured JDBC connection.
- Use `--redact-values` when sharing reports in CI/CD environments so observed database strings are masked while row identifiers remain visible.
