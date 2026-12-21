# Offline first, CalDAV sync in version 2.0, network only when sync is on

cleartasks promises that everything stays on the phone, but users with a Nextcloud or similar server want their tasks there too. Version 1.0 ships without the `INTERNET` permission; CalDAV sync follows in 2.0. Because Android grants `INTERNET` at install time and it cannot be switched on later, the 2.0 app will hold the permission but only ever connect to the server the user entered, and only while sync is turned on. There is no other network code and no library that phones home; the public source code is the proof.

The data model is CalDAV-ready from the first version: every task and list has a stable UID, and task fields map onto iCalendar `VTODO` (`SUMMARY`, `DESCRIPTION`, `DUE`, `RRULE`, `PRIORITY`, `STATUS`, `COMPLETED`). The .ics export in 1.2 and sync in 2.0 reuse that mapping, so neither needs a migration of existing data.

## Considered Options

- **Sync in the MVP:** rejected, it is the hardest part (conflicts, recurring tasks, server quirks) and would delay the first release a lot.
- **Two apps in the store, with and without sync:** rejected, double maintenance and two listings for one product.
- **Sync through DAVx⁵, cleartasks never online:** rejected, DAVx⁵ only syncs tasks for OpenTasks, Tasks.org and jtx Board.
