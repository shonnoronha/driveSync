## What and why

## How it was tested
- [ ] `./gradlew detekt ktlintCheck`
- [ ] `./gradlew check -x lint`
- [ ] On a phone (model and Android version):

## Safety
- [ ] This cannot delete, overwrite or lose a file, or it has a test proving it doesn't (PRD 3.9).
- [ ] Database changes have a migration, the exported schema and an upgrade test.
- [ ] No keys, client ids or personal details in the code or commits.
