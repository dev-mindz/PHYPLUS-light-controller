# Security policy

## Supported versions

Only the latest release on the [Releases page](../../releases/latest) gets fixes.
"BeamCtl Pre" preview builds are for testing only.

## Reporting a vulnerability

Please do **not** open a public issue for a security problem. Report it privately through
**[Report a vulnerability](../../security/advisories/new)** on the Security tab of this repository.
You can expect an answer within a week.

BeamCtl talks to lamps over Bluetooth LE, has no server and collects no data. It uses the internet only for its own
updates: the list of releases and the APK from this repository, over HTTPS. Before the installer opens, the app checks the
APK's SHA-256, app id, signing key and version.
