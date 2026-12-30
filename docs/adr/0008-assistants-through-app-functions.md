# Assistants use the tasks through app functions

From version 1.8 an assistant on the phone, Gemini first, can list the lists, find open tasks, add tasks and goods, check off and delete. It does so through Android's app functions (Android 16 and newer) with the stable Jetpack library `androidx.appfunctions` 1.0.0. The functions are a thin layer over `TaskRepository`, so reminders, repetition and shopping follow the same rules as in the app. Accepted by the owner on 30.12.2026.

This is a second way in, next to the provider that follows the OpenTasks contract (ADR 0004). The provider serves apps that show tasks, with a permission the user grants to each app. App functions serve assistants, which Android itself admits: only they hold `EXECUTE_APP_FUNCTIONS`. As the user cannot choose among them there, cleartasks has a switch of its own, off until the user turns it on, because what an assistant reads can end up on its provider's servers. The switch does not move to a new phone.

## Considered Options

- **A permission instead of a switch:** not possible, Android asks the user for none here.
- **Relying on the state Android keeps for each function:** not enough, it is set some time after the switch and can lag behind. Each function asks the switch itself; Android's state only keeps the functions out of sight.
- **Handing out notes:** rejected, they are the likeliest place for something confidential. An assistant can write a note into a new task but never reads one.
- **No deleting, as Google advises against destructive functions:** the owner wants it. It is a function of its own, so it can go alone if Google objects.
- **The 1.1.0 preview of the library:** rejected, still changing.

## Consequences

- Nothing is guessed: a list name that fits several lists, a time without a date or an unknown list is an error with a message in English for the assistant.
- Checking off and deleting take the id and the due date the assistant has seen. A call that is repeated does not hit the next date of a repeating task.
- Deleting needs a notification with "Undo", which holds the whole task, so that it works after the process is gone. Without notifications, with 25 of them showing already, or for a task too large to fit, nothing is deleted. The way back ends when the notification does: when the user swipes it away, after a restart, or when Android removes it (after three days on Android 16 and 17).
- The descriptions of the functions are in English and are part of the interface: they are what the assistant goes by.
- Google can turn app functions off on Android 16, and has on its emulator image. `TaskFunctionsTest` skips itself there and must pass on Android 17.
- The app makes no network connection for this and asks for no new permission.
