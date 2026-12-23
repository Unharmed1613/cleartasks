# cleartasks

A plain to-do app for Android: add tasks quickly, sort them into lists, check them off. No ads, no account, no tracking. Everything stays on the device; the app only goes online if you turn on CalDAV sync with your own server (planned for version 2.0).

Version 1.1 is built and not yet released. It has:

- Several lists, for example Work and Personal, each with its own sort order
- Due dates with reminders, repeating tasks
- A Today view with everything due and overdue
- Dates typed into the title, such as "Trash tomorrow 6 pm", in English and German
- Important tasks at the top, and a note for each task
- Swiping to check off or delete, with a choice for each direction
- "Done", "In 1 hour" and "Tomorrow" right in the reminder
- Undo after checking off and deleting
- Light and dark, English and German

To the minute, reminders need the "Alarms & reminders" permission; without it they can be noticeably late. Tasks are not part of the Android backup and do not move to a new phone until export and import arrive in version 1.2.

Kotlin and Jetpack Compose, Android 8.0 and newer. The domain language is in [GLOSSARY.md](GLOSSARY.md), design decisions in [docs/adr](docs/adr).

## License

The source code is public so that anyone can read and review it. It is **not open source**: using, running, building, copying, modifying or distributing it requires written permission from the rights holder, Timo Genzen. See [LICENSE](LICENSE).
