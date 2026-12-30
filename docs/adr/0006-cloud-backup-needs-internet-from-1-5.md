# Backups to the user's own cloud, with the internet permission from version 1.5

Tasks should survive a lost phone without anyone having to think of the export. From version 1.5 cleartasks can back up by itself to a folder on the phone or to the user's own Koofr, Google Drive or Dropbox. The app talks to the chosen service directly, so 1.5 requests `INTERNET` and `ACCESS_NETWORK_STATE`, earlier than ADR 0001 planned. All of it is off by default. Without a cloud backup turned on, the app makes no connection. Accepted on 24.12.2026. Koofr was built first, on 25.12.2026, Google Drive and Dropbox a day later, the folder on the phone and the switch for Android's backup on 30.12.2026.

A backup is the `.ics` file of the export, readable and not encrypted: it opens without cleartasks, and there is no password to lose. Restoring goes through the import with its preview, so it adds what is missing and never deletes.

This extends ADR 0001 and ADR 0004: besides the CalDAV server entered by the user, the app may connect to the one cloud service chosen for backups. CalDAV sync itself stays in 2.0.

## Considered Options

- **Hand the file to the cloud app through Android's share sheet:** rejected, it needs no permission but has to be done by hand every time.
- **Only Android's folder picker:** kept for folders on the phone. Google Drive and Dropbox do not appear to offer folders there.
- **Encrypted backups with a password:** rejected, a forgotten password would make the backup worthless.

## Consequences

- Google Drive needs `play-services-auth`, the first library from Google Play services in the app. It is only called for Google Drive. Koofr and Dropbox are reached over plain HTTPS without an SDK.
- Google Drive is used with `drive.file` and Dropbox with an app folder, so the app sees only its own files. Koofr has no such limit; the app gets access to all files and uses only `/cleartasks`.
- Koofr has no PKCE, so its client secret is in the public code, as Koofr allows for public apps. Another app on the phone that claims the same return address could catch a sign-in. Once Koofr has PKCE, switch to it.
- `ServiceTransport` is the only code of the app that opens a connection, and it refuses every host but those of the three services. Signing in to Google is up to Play services on the phone.
- Only one service is connected at a time, and one that cleartasks is not registered with is not offered (`Registration`). Google Drive is only offered where Play services are.
- In Google Drive the app looks for its files by name and not by folder, so the user may move them. It cannot see files it has not made.
- One file for each day with changes, named after the day and four random characters for the installation. Only the seven newest of the same installation are kept, and older ones go only once the new one is listed.
- Backups found when connecting are asked about first. Until the answer nothing is saved, so that a new, empty phone cannot push out what it is about to get back.
- Credentials are encrypted with a key in the Android Keystore and stay out of every backup.
- A folder on the phone is reached through the access Android gives for the folder the user picks, without a permission and without a network. A backup is written aside, read back and only then takes the place of that day's file, which is put back if that fails. The app says when choosing that this does not help once the phone is lost.
- Android's own backup to the Google account is a separate switch, off by default. `TasksBackupAgent` hands over nothing while it is off, nor when Android does not encrypt on the device (no screen lock, Android 8). A direct move to a new phone obeys the switch too. The sign-in, the folder and the id of the installation stay out; after a restore the app forgets the old widgets and which permissions it has asked for.
- The store listing, website, README and privacy policy must stop saying that the app has no internet permission before 1.5 is released.
