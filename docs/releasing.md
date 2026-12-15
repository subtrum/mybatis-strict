# Releasing MyBatis Strict to Maven Central

This document describes the release preparation, verification, and staging workflow backed by [`.github/workflows/release.yml`](../.github/workflows/release.yml). Never commit publishing tokens, GPG private keys, or passphrases to this repository.

## Published SDK Modules

The `-Prelease` Maven profile deploys the root POM and the 7 published SDK modules (excluding `mybatis-strict-tests` and `mybatis-strict-sample`):

1. `mybatis-strict-bom` (BOM POM)
2. `mybatis-strict-annotation` (JAR + `-sources.jar` + `-javadoc.jar`)
3. `mybatis-strict-core` (JAR + `-sources.jar` + `-javadoc.jar`)
4. `mybatis-strict-spring` (JAR + `-sources.jar` + `-javadoc.jar`)
5. `mybatis-strict-spring-boot-autoconfigure` (JAR + `-sources.jar` + `-javadoc.jar`)
6. `mybatis-strict-spring-boot3-starter` (JAR + `-sources.jar` + `-javadoc.jar`)
7. `mybatis-strict-spring-boot4-starter` (JAR + `-sources.jar` + `-javadoc.jar`)

## Required Repository Secrets

Configure the following secrets in GitHub repository settings before running the release workflow (values stay in GitHub Secrets only):

- `MAVEN_CENTRAL_USERNAME` — Sonatype Central Portal token username
- `MAVEN_CENTRAL_TOKEN` — Sonatype Central Portal token password
- `MAVEN_GPG_PRIVATE_KEY` — ASCII-armored GPG private key whose public key is published to a standard keyserver
- `MAVEN_GPG_PASSPHRASE` — Passphrase for the GPG private key

## Pre-Release Checklist

1. **Update versions across all POMs** to a non-`SNAPSHOT` release version (for example `0.1.0`) and update `CHANGELOG.md` and `README.md` / `README.zh-CN.md` version snippets as appropriate.
2. **Verify style, architecture, and zero-warning SDK Javadoc locally** (JDK 21+):
   ```sh
   mvn spotless:check validate
   mvn clean compile source:jar-no-fork javadoc:jar -Dmaven.javadoc.failOnWarnings=true \
     -pl mybatis-strict-annotation,mybatis-strict-core,mybatis-strict-spring,mybatis-strict-spring-boot-autoconfigure,mybatis-strict-spring-boot3-starter,mybatis-strict-spring-boot4-starter
   ```
3. **Run the full 4-way database verification matrix** against MySQL 8.4 (`127.0.0.1:13306`), PostgreSQL 17 (`127.0.0.1:15432`), and in-memory H2 (see [testing.md](testing.md)):
   - Boot 4 + JDK 21: `bash scripts/test.sh clean`
   - Boot 3 + JDK 21: `bash scripts/test.sh clean -Pboot3-tests`
   - Boot 4 + JDK 17: `JAVA_HOME=/path/to/jdk17 bash scripts/test.sh clean -Dspotless.skip=true`
   - Boot 3 + JDK 17: `JAVA_HOME=/path/to/jdk17 bash scripts/test.sh clean -Pboot3-tests -Dspotless.skip=true`

## Triggering & Publishing a Release

1. Commit the version update to `main` and create a matching Git tag `v<version>` (the workflow fails if the tag does not match `v${project.version}` or if the version still contains `SNAPSHOT`):
   ```sh
   git tag -a v0.1.0 -m "Release 0.1.0"
   git push origin main v0.1.0
   ```
2. GitHub Actions runs `.github/workflows/release.yml`:
   - `verify`: executes the 4-way matrix (`boot4-jdk21`, `boot3-jdk21`, `boot4-jdk17`, `boot3-jdk17`) with MySQL 8.4 and PostgreSQL 17 service containers.
   - `publish`: verifies all 4 secrets and the release version, then runs:
     ```sh
     mvn -B -ntp -Prelease -DskipTests -pl '!mybatis-strict-tests,!mybatis-strict-sample' deploy
     ```
     which signs all artifacts with GPG and stages the bundle to Maven Central Portal without auto-publishing (`autoPublish=false`).
3. **Manual publish confirmation**: sign in to the Sonatype Central Portal, inspect the staged deployment (verify POM metadata, signatures, checksums, `-sources.jar`, and `-javadoc.jar` for every published module), and click **Publish** once satisfied.
4. **Post-release**: bump all POMs to the next `-SNAPSHOT` development version on `main`.
