# Contributing to Drive Sync

Thanks for helping. This app moves people's files, so the bar is "never lose data": a change that makes sync faster
but less safe will not be merged.

## Before you start
- Read [`docs/PRD.md`](docs/PRD.md), above all section 3.9 (the sync safety rules). Every change to the sync engine
  must keep all ten rules.
- For anything bigger than a small fix, open an issue first so we can agree on the approach.
- Bugs: attach the activity log (Activity → Share log, with names hidden) and say which phone and Android version.

## Building
You need JDK 21 and the Android SDK. Signing in needs your own Google Cloud OAuth client; the README explains how.
Client ids go in `local.properties`, which is git-ignored. Never commit keys, client ids or keystores.

## Checks
```bash
./gradlew detekt ktlintCheck          # style (./gradlew ktlintFormat fixes most of it)
./gradlew check -x lint               # unit tests and coverage gates
./gradlew :core-sync:test             # the sync engine only, fast
./gradlew :app:recordRoborazziDebug   # update app/screenshots after a UI change
```
Pull requests run the same checks in CI.

## How the code is organised
- `core-sync` is pure Kotlin: the planner, the executor and the safety rules. Fakes for the phone and Drive live in
  its `testFixtures`. New sync behaviour starts here, with tests, before any Android or Drive code.
- `core-drive` talks to the Drive REST API; `core-local-storage` to the phone through the Storage Access Framework;
  `core-data` is Room and DataStore; `core-work` is WorkManager; `feature-*` are the Compose screens.

## Sync engine changes
- Add scenario tests with the `Phone` harness (`core-sync/src/test/.../engine/EngineHarness.kt`): crash and
  failure injection are built in. A change that can delete or overwrite anything needs a test proving it can't
  lose data.
- Keep test names short: some filesystems limit file name length, and test report names include them.
- Database changes need a Room migration, the exported schema in `core-data/schemas`, and an upgrade test.

## Style
- Kotlin official style, enforced by ktlint and detekt.
- Plain, short user-facing text, in `strings.xml` only (so it can be translated).
- Commit messages say what changed and why, in the imperative ("Add …", "Fix …").

## Conduct
Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).
