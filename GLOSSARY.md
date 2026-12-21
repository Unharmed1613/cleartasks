# cleartasks

A plain to-do app for Android: tasks are entered quickly, kept in lists and checked off, on the device and without an account.

## Tasks and lists

**Task**:
Something the user wants to get done, with a title and at most one **Due date**. Belongs to exactly one **List**.
_Avoid_: Todo, item, entry

**List**:
A named collection of **Tasks**, such as Work or Personal. Every **Task** is in one List; there are no nested Lists.
_Avoid_: Project, category, folder

**Done**:
The state of a **Task** that has been checked off. A Done Task stays at the end of its **List** until it is deleted.
_Avoid_: Completed, finished, archived

**Important**:
A yes/no mark on a **Task** that puts it at the top of its **List**. There are no other priority levels.
_Avoid_: Priority, star, flag

**Note**:
Plain free text attached to a **Task**, below its title.
_Avoid_: Description, details, comment

## Time

**Due date**:
The day a **Task** should be done, optionally with a time of day.
_Avoid_: Deadline, date, due

**Overdue**:
A **Task** that is not **Done** and whose **Due date** has passed.

**Reminder**:
A notification that a **Task** is due. Fires at the time of the **Due date**, or at the **Default reminder time** when the Due date has no time.
_Avoid_: Alarm, alert, notification

**Default reminder time**:
The time of day at which **Reminders** fire for **Tasks** whose **Due date** has no time. 9:00 unless the user changes it.

**Snooze**:
Moving a **Reminder** to later, for example by one hour, without changing the **Due date**.
_Avoid_: Postpone, later

**Recurrence**:
The rule that gives a **Task** its next **Due date** when it is checked off, for example every Monday. The next Due date is always counted from the previous Due date, never from the day it was checked off.
_Avoid_: Repeat, repetition, series

## Views

**Today**:
The view of all **Tasks** from all **Lists** that are due today or **Overdue**.
_Avoid_: Agenda, dashboard, inbox

**Upcoming**:
The view of all **Tasks** due in the next seven days, grouped by day.
_Avoid_: Week, next

## Entering tasks

**Date phrase**:
The part of a typed title that names a **Due date** or **Recurrence**, such as "tomorrow 6 pm" in "Trash tomorrow 6 pm". It is removed from the title when the **Task** is saved.
_Avoid_: Smart date, natural language date, parsed date

## Sync

**Sync**:
Keeping **Lists** and **Tasks** the same as on the user's own CalDAV server. Off unless the user turns it on.
_Avoid_: Backup, cloud, account
