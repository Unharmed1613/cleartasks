# clearcal reads due tasks through a cleartasks content provider

clearcal, the planned calendar of the clear apps, should show due tasks and let the user check them off, but cleartasks must not wait for clearcal. cleartasks will offer due tasks through its own `ContentProvider`: clearcal queries tasks by date range and can mark a task done. It works offline and without a server. The provider is built when clearcal work starts; this ADR fixes the direction so the data model and the ownership stay as they are: cleartasks owns tasks, clearcal only reads them and marks them done.

Access is limited to known clear apps. A shared `signature` permission does not work, because Play App Signing signs every app with its own key. The provider checks the calling package's signing certificate against a list of SHA-256 fingerprints of the clear apps instead.

## Considered Options

- **Both apps sync with the same CalDAV server:** rejected, it needs sync, internet and a server just to show tasks on the same phone.
- **cleartasks writes due tasks into an Android calendar (`CalendarContract`):** rejected, it needs calendar permissions, duplicates data, and every calendar app would show the tasks as events.
