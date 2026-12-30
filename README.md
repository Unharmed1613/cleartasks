# cleartasks

A plain to-do app for Android: add tasks quickly, sort them into lists, check them off. No ads, no account, no tracking. Everything stays on the device; the app only goes online for what you turn on: the backup in your own Koofr, Google Drive or Dropbox, the encrypted backup that Android makes to your Google account and, planned for version 2.0, CalDAV sync with your own server. If you let an assistant use your tasks, its provider may process what it reads on its servers.

Version 1.7 is in closed testing, version 1.8 is built and not yet released. It has:

- Several lists, for example Work and Personal, each with its own sort order, by due date, age or title, or in the order you drag them into
- A list of your choice for new tasks, such as an inbox
- Subtasks, checked off one by one
- Shopping lists that sort themselves by department, understand quantities and suggest what you bought before
- Tags across all lists, typed as #tag in the title
- Several tasks at once, by pasting a text with several lines
- Due dates with reminders, repeating tasks that count from the due date or from the day they are done and can end on a date or after a number of times
- Reminders that come again: for important tasks from every 10 minutes to daily, if you want that, and for overdue repeating tasks at each next date
- A Today view with everything due and overdue, an Upcoming view with the seven days after
- Dates typed into the title, such as "Trash tomorrow 6 pm", in each of its languages
- Important tasks at the top, and a note for each task
- Swiping to check off or delete, with a choice for each direction
- "Done", "In 1 hour" and "Tomorrow" right in the reminder
- Undo after checking off and deleting
- A quick way to add a task over any app, from the quick settings, the app icon or the widget; the settings offer to add the tile
- A home screen widget for Today or a list, with checking off
- Search through titles, subtasks, notes and tags
- A color for each list
- Export and import as an iCalendar file (.ics), also from other task apps
- Automatic backup to a folder on the phone or to your own Koofr, Google Drive or Dropbox, off until you choose one
- Encrypted backup by Android to your Google account, off until you turn it on (from Android 9)
- Text and links shared from other apps become tasks
- Assistants such as Gemini can view, add, check off and delete tasks (from Android 16), off until you turn it on
- Done tasks can delete themselves after 7, 30 or 90 days, if you want that
- Light and dark, in 17 languages: Arabic, Chinese (simplified and traditional), Dutch, English, French, German, Hindi, Indonesian, Italian, Polish, Portuguese, Russian, Slovenian, Spanish, Turkish, Ukrainian

To the minute, reminders need the "Alarms & reminders" permission; without it they can be noticeably late. Tasks are only part of the Android backup, and of a direct move to a new phone, once you turn on "Google backup" under Data in the menu. Without it they move with export and import or with the backup in your cloud storage. cleartasks does not encrypt those files.

Kotlin and Jetpack Compose, Android 8.0 and newer. The domain language is in [GLOSSARY.md](GLOSSARY.md), design decisions in [docs/adr](docs/adr).

## License

The source code is public so that anyone can read and review it. It is **not open source**: using, running, building, copying, modifying or distributing it requires written permission from the rights holder, Timo Genzen. See [LICENSE](LICENSE).
