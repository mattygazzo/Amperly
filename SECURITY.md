# Security Policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems.

Use GitHub's private reporting instead: go to the **Security** tab of this repository and click **Report a vulnerability**. The report is visible only to the maintainer.

This is a hobby project maintained in spare time: reports are welcome and will be looked at, but there is no guaranteed response time.

## Supported versions

Only the latest release receives fixes.

## Automated checks

- **CodeQL** (`security-extended` queries) analyzes the Kotlin source on every change and once a week; results appear in the repository's Security tab.
- **Dependency graph** submission reports the libraries shipped inside the APK.
- **Dependabot** alerts and automatic security updates are enabled for known vulnerabilities in those libraries; GitHub Actions versions are kept up to date monthly.
- **Secret scanning** with push protection prevents credentials from being committed.

## Security design

- **Only Renault's servers.** The HTTP client refuses any request that is not HTTPS to `accounts.eu1.gigya.com` (Renault's login provider) or `api-wired-prod-1-euw1.wrd-aws.com` (Renault's connected-car API). Redirects are not followed.
- **System trust only.** Cleartext traffic is disabled and only the system certificate authorities are trusted; user-installed certificates are not.
- **Encrypted storage.** The Gigya login token, the short-lived JWT, settings and (only if you choose "Stay signed in") the password are stored in `EncryptedSharedPreferences`, with keys held in the Android Keystore.
- **No backups.** Auto-backup and device-to-device transfer are disabled for all app data.
- **No third parties.** No analytics, crash reporting, ads or tracking libraries.
- **Sign out** deletes all stored credentials and car data.

## Known, intentional behavior

- **Public API keys in the source.** The Gigya and Kamereon keys in `RenaultClient.kt` are the public keys embedded in Renault's own app (also published by the open-source `renault-api` project). They identify the client application, not the user, and grant no access without your own credentials.
- **No certificate pinning.** Renault's servers are third-party infrastructure (SAP Gigya, AWS) whose certificates can rotate without notice; pinning them would break the app unpredictably. The host allow-list and system-only trust are used instead. The corresponding CodeQL rule (`java/android/missing-certificate-pinning`) is excluded in `.github/codeql/codeql-config.yml` for this reason.
