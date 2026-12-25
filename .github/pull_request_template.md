## Summary
What changed and why?

## Checklist
- [ ] Read-only guarantees preserved (`SqlGuard` `SELECT`-only, parameterized SQL, validated/quoted identifiers)
- [ ] No Hibernate imports outside `MappingExtractor` and its tests
- [ ] No Spring dependency in `rowguard-core` or `rowguard-cli`
- [ ] Unit and/or Testcontainers integration tests added
- [ ] `./mvnw -B verify` passes locally (Spotless + JaCoCo >= 80%)
