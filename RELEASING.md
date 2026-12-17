# Releasing

This repository contains two Gradle plugins, `com.ibm.cics.bundle` and `com.ibm.cics.appdeploy`. They are one Gradle project with one version in `build.gradle.kts`, so every release includes both.

## Prerequisites

- Write access to this repository
- The `version` in `build.gradle.kts` on `main` must be a `-SNAPSHOT` version (e.g. `1.0.14-SNAPSHOT`). The Prepare Release workflow fails if it is not.
- If you are also releasing [cics-bundle-common](https://github.com/IBM/cics-bundle-common), release it first and wait until it is on Maven Central. The plugins depend on it.

## Steps

1. **Trigger the release workflow** — go to Actions → Prepare Release → Run workflow, or run:
   ```bash
   gh workflow run prepare-release.yml
   ```
   This runs `./gradlew setReleaseVersion` and opens a PR from a `release/<version>` branch into `main`. The PR strips `-SNAPSHOT` from `build.gradle.kts` and sets the plugin version (`id 'com.ibm.cics.bundle'` and `id 'com.ibm.cics.appdeploy'`) in `README.md` and in the `build.gradle` of each sample listed in the `setReleaseVersion` task.

2. **Make any manual changes on the release branch** — the workflow does not make these changes:
   - If the version of `cics-bundle-common` has changed, update the `com.ibm.cics:cics-bundle-common` dependency in `build.gradle.kts` by hand.

3. **Review and merge the PR** — merging triggers `gradle-build.yml` on `main`, which runs `./gradlew build publishAll`. Check the progress of the build under [Actions](https://github.com/IBM/cics-bundle-gradle/actions).

4. **Check Maven Central and the Gradle Plugin Portal** — for a release (non-SNAPSHOT) version, `publishAll` builds and tests, then runs these in order, stopping at the first failure:
   1. `publish` stages the artifacts in `build/staging-deploy`.
   2. `jreleaserFullRelease` uses JReleaser to publish directly to Maven Central from `build/staging-deploy`, with no Sonatype staging step, then creates the GitHub release and the `v<version>` tag. JReleaser is the only thing that creates the tag.
   3. `publishPlugins` publishes directly to the Gradle Plugin Portal.

   Maven Central comes before the Plugin Portal because it is the step most likely to fail, and neither publish can be undone. If Maven Central or the GitHub release fails, nothing is published to the Plugin Portal.

   JReleaser waits for Maven Central to validate the upload and request publication, but does not wait for Central to finish publishing (`skipPublicationCheck`), which can take hours. A green build therefore does not mean the version is on Maven Central yet. After the build finishes, check that the new version is available, and check the deployment status at [central.sonatype.com/publishing/deployments](https://central.sonatype.com/publishing/deployments) if it doesn't appear:
   - Maven Central: [repo.maven.apache.org/maven2/com/ibm/cics/cics-bundle-gradle/](https://repo.maven.apache.org/maven2/com/ibm/cics/cics-bundle-gradle/). Search results are cached, so browse this URL instead.
   - Gradle Plugin Portal: [plugins.gradle.org/plugin/com.ibm.cics.bundle](https://plugins.gradle.org/plugin/com.ibm.cics.bundle)

   For a `-SNAPSHOT` version, `publishAll` only publishes to the local `build/staging-deploy` directory.

5. **Automation takes over** — `post-release.yml` runs when `build.gradle.kts` changes on `main` and the version is not a SNAPSHOT. It:
   - Computes the next patch SNAPSHOT (e.g. `1.0.14` → `1.0.15-SNAPSHOT`)
   - Runs `./gradlew setVersion` and opens a `develop/<version>` PR

6. **Merge the next-dev PR** — no rush, merge when ready.

## If a release fails part way

The Maven Central, GitHub and Plugin Portal publishes cannot be undone and cannot be repeated for the same version, so a failed release needs a retry of only the steps that did not complete. Work out which steps completed first: look for the version on Maven Central and the Plugin Portal, and for the `v<version>` tag and GitHub release.

| What happened | State | What to do |
|---|---|---|
| Build or tests failed | Nothing published | Fix the problem and re-run the workflow, or merge a fix. |
| `jreleaserFullRelease` failed before Maven Central accepted the upload | Nothing published | Fix the problem and re-run the failed workflow run. |
| Maven Central accepted the upload, but the GitHub release failed | On Central, no tag, nothing on the Plugin Portal | Create the GitHub release and `v<version>` tag by hand (or run `./gradlew jreleaserRelease` locally), then publish to the Plugin Portal as below. Do not re-run the workflow: Maven Central rejects a version it already has. |
| Maven Central and GitHub succeeded, but `publishPlugins` failed | On Central and GitHub, nothing on the Plugin Portal | Run `./gradlew publishPlugins` locally. It does not re-run the Maven Central or GitHub steps. |

Run any retry from a checkout of the merge commit that was released, not from a later commit. Running a task on its own uses the same credentials as the workflow, so it needs the Plugin Portal key and secret for `publishPlugins`, and the signing key. The JReleaser tasks also need the GitHub token and Maven Central credentials, because JReleaser validates all of its configuration up front. Never run `publishAll` or the whole workflow again for a version that is already partly published.

## Adding a sample that names the plugin version

`setReleaseVersion` only updates the files listed in `build.gradle.kts`. If you add a sample whose `build.gradle` has `id 'com.ibm.cics.bundle' version '...'` or `id 'com.ibm.cics.appdeploy' version '...'`, add its path to that list, or it keeps the old version after a release.
