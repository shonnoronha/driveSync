# Security policy

## Reporting a vulnerability
Please **do not** open a public issue. Use GitHub's private reporting instead: the repository's **Security** tab →
**Report a vulnerability**. You will get an answer within a week.

Useful to include: what an attacker could do, the steps to reproduce, and the app version and Android version.

## In scope
- Anything that could lose, overwrite or leak a user's files, on the phone or on Drive.
- Access tokens or file contents ending up in logs, backups or other apps.
- Ways for another app on the phone to make Drive Sync read, write or upload files it should not.

## Out of scope
- The user's own Google Cloud OAuth client being misconfigured.
- Problems in Google Play services, the Drive API or Android itself (report those to Google).

## Supported versions
Only the latest release gets fixes.
