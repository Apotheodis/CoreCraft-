# GitLab CI

`.gitlab-ci.yml` is set up to build the Forge 1.20.1 project on every push to main.

## Limitations
- The dependency JARs (AzureLib, Fancy Tab Sections, FTB Quests) are not in the repository.
- The pipeline will warn and may fail on compile if those JARs are missing from `forge-1.20.1/libs/`.

## To make CI fully green
1. Upload the required JARs as CI artifacts or use a secure file variable.
2. Or temporarily comment out the hard dependency references for a minimal compile-only check.

Artifacts (the mod JAR) are kept for 1 week when the build succeeds.
