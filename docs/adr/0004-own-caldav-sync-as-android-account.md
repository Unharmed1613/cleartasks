# Own CalDAV sync as an Android account, tasks offered through the OpenTasks contract

The owner wants the task lists of their mail provider (Hetzner, Nextcloud, mailbox.org and others) on the phone without installing DAVx⁵, the same way clearcal now syncs calendars itself (clearcal ADR 0005). cleartasks brings its own CalDAV sync for tasks (`VTODO`). It registers its own Android account type with a sync adapter, keeps the password in Android's AccountManager, and finds the server through `/.well-known/caldav`, so for most providers the mail address and password are enough. cleartasks offers all its tasks, local and synced, through a content provider that follows the OpenTasks `TaskContract` under cleartasks' own authority, so clearcal and other task-aware apps can read and change them (clearcal ADR 0003). The sync stays in version 2.0 as set out in ADR 0001; the MVP keeps shipping without `INTERNET` (decision 21.12.2026).

DAVx⁵ stays an option. DAVx⁵ only writes tasks into OpenTasks, Tasks.org and jtx Board, and cleartasks cannot join that list. So cleartasks also works the other way round: it reads and writes the task lists that DAVx⁵ keeps in OpenTasks or Tasks.org, through their `TaskContract` providers, without copying them. Those apps then only serve as storage, and cleartasks is the app the user works in.

## Considered Options

- **Private content provider for clearcal only, access checked by signing-certificate fingerprint** (former ADR 0002, deleted): dropped, a private interface helps only clearcal, while the `TaskContract` serves clearcal and every other app that speaks it.
- **Sync only through DAVx⁵, cleartasks never online:** rejected again, DAVx⁵ cannot write into cleartasks, and the owner does not want to need a second app.
- **Register under the OpenTasks authority `org.dmfs.tasks`:** impossible, Android allows each authority once and OpenTasks may be installed.
- **Copy tasks from OpenTasks or Tasks.org into cleartasks' own database:** rejected, two copies of the same task drift apart and changes would need a second sync.
- **jtx Board as a further source:** later, its provider has its own contract, not `TaskContract`.

## Consequences

- cleartasks requests `INTERNET`. Only the sync goes online, only to the server the user entered. The promise in ADR 0001 stays: no other network code, no library that phones home.
- Other apps see cleartasks' tasks only if they know its provider authority. Apps that only look for OpenTasks or Tasks.org will not find them. clearcal is built to know it.
- Access to the provider is guarded by read and write permissions of cleartasks' own, which the user grants to each app, as OpenTasks and Tasks.org do. A permission defined by an app installed after the asking app may need that app to be reinstalled; this is tested before release.
- Reading lists from OpenTasks or Tasks.org needs their task permissions, which the user grants in cleartasks.
- Removing the account in Android settings removes its lists from the phone, not from the server. Local lists belong to no account.
- The sync needs a conflict rule and a rule for recurring tasks; both are fixed in the spec.
- Libraries, checked 21.12.2026: dav4jvm (MPL-2.0, WebDAV/CalDAV), ical4j (BSD-3-Clause, iCalendar), OkHttp (Apache-2.0), OpenTasks contract and lib-recur (Apache-2.0). Not usable because GPL-3: DAVx⁵, ical4android, synctools, Tasks.org, jtx Board; their code is not read for copying. MPL-2.0 is file-based: unmodified dav4jvm can be used in cleartasks; changes to its files would have to be published under MPL-2.0.
- Development and tests run against a local CalDAV server (Radicale in a container). Tests against Hetzner stay few and spaced out, because too many requests block the shared IP.
- Whether Hetzner's webmail (Horde) offers task lists over CalDAV at all is still open; the owner checks.
- Since 26.12.2026 the provider exists, as far as the agenda of clearlauncher needs it: open tasks outside of shopping lists can be read and checked off. It refuses SQL filters rather than ignoring them. The permission can be granted to an app that was installed before cleartasks (tested on Android 16); it is lost when cleartasks is uninstalled.
- Since 30.12.2026 `status = 0` with the same `seen_due` takes the last check-off of a task through the provider back, for "Undo" in clearlauncher. It works while the process of cleartasks lives. The provider's meta-data `eu.cleartasks.CAN_UNDO` tells other apps that it can.
