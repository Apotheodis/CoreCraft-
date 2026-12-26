# Security Policy

## Supported versions

| Version | Supported |
| --- | --- |
| 0.1.x | yes |

## Reporting a vulnerability

Report security issues privately to the repository owner (Theosis) through GitLab confidential issues on `leonardo.devrkart/corecraft-java-port`. Do not open public issues for vulnerabilities.

## Scope notes

- The Bedrock importer rejects archive entries with absolute paths or `..` segments and limits archive size and entry count.
- Optional mod integrations are accessed reflectively and never required.
- Configuration values are clamped on load; malformed config files fall back to defaults.
