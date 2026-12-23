# Releasing

A release is a GitHub Release `vX.Y.Z` published from `master`. The `release` workflow builds the Maven bundle, signs it and uploads it to Maven Central.

## Steps

1. Open a pull request that sets `VERSION_NAME` in `gradle.properties` and adds a `## [X.Y.Z] - YYYY-MM-DD` heading to `CHANGELOG.md`. Merge it.
2. On GitHub, create a Release with the tag `vX.Y.Z` on `master` and publish it.
3. The workflow runs four jobs:
   - `preflight` checks that the `maven-central` environment is protected (required reviewers, no self-review, and deployment policies for exactly `master` and `v*`).
   - `ci` runs the tests and the lint, the same workflow as the pull requests.
   - `package` builds the bundle **without a signature and without access to any secret**, and keeps it as an artifact.
   - `publish` waits for approval of the `maven-central` environment.
4. A reviewer of the environment approves the deployment. Whoever published the Release cannot approve it. **Before approving, check that the commit of the run is in `master`** and that the tag was created by a maintainer: the environment accepts any tag named `v*`, and the workflow that runs is the one of the tagged commit.
5. `publish` checks the digest of the bundle, signs it, verifies it and uploads it to Maven Central. The digest only guards the transfer from `package` to `publish`: what the build put inside the five artifacts is signed as it is, so the check of the commit in step 4 is what keeps a tampered build from being signed. When Central validates it, the run summary shows `deployment <id> VALIDATED`.
6. In the [Central Portal deployments page](https://central.sonatype.com/publishing/deployments), publish the deployment with that id (or drop it). Nothing is on Maven Central before this click.
7. Check that the version is listed: `curl -s https://repo1.maven.org/maven2/com/starkbank/cocoatouch/maven-metadata.xml`.

If the version is already on Maven Central the run goes red: Central refuses a version it already has, and nothing is published.

## What the workflow refuses

- A tag that is not `v` followed by `VERSION_NAME`, a `VERSION_NAME` that is not a plain version, a `CHANGELOG.md` without a heading for the version, or a commit that is not in `master` (the `package` job, before the bundle is built).
- A bundle with anything other than the five artifacts of the version (`.aar`, `.pom`, `.module`, sources and javadoc jars) and their checksums (`scripts/verify-central-bundle.sh`, before signing).
- A missing secret or a malformed key fingerprint: the message names every one that is missing.

## Dry run

Run the `release` workflow by hand (Actions, Run workflow) with a version whose suffix starts with `dryrun`, such as `0.0.0-dryrun`. From `master` it builds, signs and uploads a bundle named as a dry run, waits for Central to validate it, and drops it. Nothing is published. Run it whenever the pipeline changes.

From any other branch only `preflight`, `ci` and `package` can run: the environment accepts deployments from `master` and `v*` tags only, so `publish` is refused. That is enough to try a change to the build or the packaging before it is merged.

## The `maven-central` environment

| Kind | Name | What it holds |
|---|---|---|
| Secret | `GPG_PRIVATE_KEY` | The armored private key that signs the bundle |
| Secret | `GPG_PASSPHRASE` | Its passphrase |
| Secret | `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` | A Central Portal user token |
| Variable | `GPG_KEY_FINGERPRINT` | The 40 hexadecimal characters of that key |

Keep these secrets on the environment only. A secret with the same name on the repository or the organization would reach workflows that no reviewer approves.

An admin of the repository sets it up once:

1. In the environment settings: required reviewers (at least two people, so that someone other than whoever published the Release can approve), prevent self-review, and deployment refs exactly `master` and `v*`. The `preflight` job fails if there is no reviewer, if self-review is allowed, or if the deployment refs are not exactly those two.
2. `gh variable set GPG_KEY_FINGERPRINT --env maven-central --repo <owner/repo>` (it asks for the value).
3. `gpg --armor --export-secret-keys <fingerprint> | gh secret set GPG_PRIVATE_KEY --env maven-central --repo <owner/repo>`.
4. `gh secret set GPG_PASSPHRASE --env maven-central --repo <owner/repo>`, and the same for `CENTRAL_USERNAME` and `CENTRAL_PASSWORD`. Do not use `--body`: without it `gh` asks for the value and it stays out of the command line and the shell history.
5. A repository ruleset on the tags `refs/tags/v*` that restricts who can create, update and delete them to the release maintainers. The environment accepts any tag named `v*`, and the workflow that runs is the one of the tagged commit, so without this rule the only gate before the key is the reviewer.
6. Run the dry run from `master`.

The public key must be on a public keyserver, or Central refuses the signature. The `publish` job refuses to sign if the imported key does not have the fingerprint in `GPG_KEY_FINGERPRINT`.

## If a run fails

- **A secret or the fingerprint is reported missing:** add it to the environment and re-run the job.
- **The upload fails or Central reports errors:** the run summary has the deployment id; drop it in the Central Portal and fix the cause. A version that Central already has cannot be uploaded again.
- **Re-running `publish` after a successful upload:** the first deployment is still waiting for your click, so the re-run creates a second one for the same version. Drop the earlier deployment in the Central Portal first.
- **Publish only through this workflow.** A version published any other way makes the next upload of that version fail.
