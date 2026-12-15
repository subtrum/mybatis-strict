## Summary

<!-- Briefly describe what this PR changes and why. -->

## Contract & Governance Impact

- [ ] No public contract changes, or `docs/contract.md`, `docs/error-codes.md`, `llms.txt`, `skills/mybatis-strict/SKILL.md`, `README.md`, and `README.zh-CN.md` have all been synchronized
- [ ] `mybatis-strict-core` remains free of Spring and heavy third-party dependencies
- [ ] Interfaces declare pure contracts only (no `default` methods); no ternary operators (`? :`) introduced

## Verification

- [ ] `mvn validate` (Enforcer + Spotless + Checkstyle) passed
- [ ] Boot 4 test suite (`bash scripts/test.sh`) passed
- [ ] Boot 3 test suite (`bash scripts/test.sh -Pboot3-tests`) passed
