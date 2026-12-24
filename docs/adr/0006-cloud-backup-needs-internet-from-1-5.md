# Backups to the user's own cloud, with the internet permission from version 1.5

Tasks should survive a lost phone without anyone having to think of the export. From version 1.5 cleartasks can back up by itself to a folder on the phone or to the user's own Koofr, Google Drive or Dropbox. The app talks to the chosen service directly, so 1.5 requests `INTERNET` and `ACCESS_NETWORK_STATE`, earlier than ADR 0001 planned. All of it is off by default. Without a cloud backup turned on, the app makes no connection. Accepted on 24.12.2026, not built yet.

A backup is the `.ics` file of the export, readable and not encrypted: it opens without cleartasks, and there is no password to lose. Restoring goes through the import with its preview, so it adds what is missing and never deletes.

This extends ADR 0001 and ADR 0004: besides the CalDAV server entered by the user, the app may connect to the one cloud service chosen for backups. CalDAV sync itself stays in 2.0.

## Considered Options

- **Hand the file to the cloud app through Android's share sheet:** rejected, it needs no permission but has to be done by hand every time.
- **Only Android's folder picker:** kept for folders on the phone. Google Drive and Dropbox do not appear to offer folders there.
- **Encrypted backups with a password:** rejected, a forgotten password would make the backup worthless.

## Consequences

- Google Drive needs `play-services-auth`, the first library from Google Play services in the app. It is only called for Google Drive. Koofr and Dropbox are reached over plain HTTPS without an SDK.
- Google Drive is used with `drive.file` and Dropbox with an app folder, so the app sees only its own files. Koofr has no such limit; the app gets access to all files and uses only `/cleartasks`.
- Credentials are encrypted with a key in the Android Keystore and stay out of every backup.
- Android's own backup to the Google account becomes a separate switch, off by default, and only runs when Android encrypts it on the device.
- The store listing, website, README and privacy policy must stop saying that the app has no internet permission before 1.5 is released.
