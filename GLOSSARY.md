# cleartasks

A plain to-do app for Android: tasks are entered quickly, kept in lists and checked off, on the device and without a cleartasks account; lists can optionally be synced with the user's own CalDAV server.

## Tasks and lists

**Task**:
Something the user wants to get done, with a title and at most one **Due date**. Belongs to exactly one **List**.
_Avoid_: Todo, item, entry

**Subtask**:
A step of a **Task**, with a title and nothing else. It is checked off by itself; checking off the Task checks off all its Subtasks. A Subtask has no Subtasks.
_Avoid_: Checklist item, child, step

**Tag**:
A word on **Tasks** of any **List** that belong together, typed with a # in the title and removed from it on saving. A Tag exists as long as a Task has it.
_Avoid_: Label, category, keyword

**List**:
A named collection of **Tasks**, such as Work or Personal. Every **Task** is in one List; there are no nested Lists. A List is made for Tasks or as a **Shopping list**, and stays that.
_Avoid_: Project, category, folder

**Default list**:
The **List** that new **Tasks** from **Today**, **Upcoming** and **Quick add** go to. Until the user chooses one, it is the one opened last. The app can add a List named “Inbox” for it, which is a List like any other. Never a **Shopping list**.
_Avoid_: Inbox, standard list

**List color**:
One of 24 fixed colors that marks a **List** with a dot, on its tab and wherever its **Tasks** stand among those of other Lists. A List has none until the user picks one.
_Avoid_: Tag, label, theme

**Done**:
The state of a **Task** that has been checked off. A Done Task stays at the end of its **List** until it is deleted.
_Avoid_: Completed, finished, archived

**Done copy**:
What stays among the **Done** Tasks when a **Task** with a **Recurrence** is checked off: a Task of its own with the title, the **Subtasks**, the **Tags**, the previous **Due date** and no Recurrence. The recurring Task itself moves on and stays open. Undoing the check-off removes the copy; opening the copy again later makes it a one-off Task.
_Avoid_: Instance, occurrence, history entry

**Important**:
A yes/no mark on a **Task** that puts it at the top of its **List**. There are no other priority levels.
_Avoid_: Priority, star, flag

**Custom order**:
The order of a **List** that the user makes by dragging its **Tasks**. It is one of the ways a List can be sorted, and is kept while the List is sorted another way. Important Tasks stand on top in it too. Dragging a Task while the List is sorted another way turns it on, starting from the order that was shown; that can be undone.
_Avoid_: Manual sorting, position, rank

**Clean-up**:
Deleting **Done** Tasks by itself, a number of days after they were checked off. Off until the user turns it on; one setting for all **Lists** but **Shopping lists**, which are never cleaned up.
_Avoid_: Archive, auto-delete, purge

**Note**:
Plain free text attached to a **Task**, below its title.
_Avoid_: Description, details, comment

## Shopping

**Shopping list**:
A **List** for things to buy. Its open entries stand under their **Departments**; each has a title and a Department, but no **Due date**, **Note**, **Subtasks** or **Tags**. Each **Good** stands on it once at most.
_Avoid_: Grocery list, cart

**Department**:
One of twelve parts of a shop where a **Good** is found, such as Drinks. The app picks it by the word; the user's own choice counts from then on. Each **Shopping list** has its own order of them.
_Avoid_: Aisle, category, section

**Good**:
Something that has been on a **Shopping list**, remembered by its name without a quantity, to be suggested again. Forgetting it takes it from the suggestions, not from a list.
_Avoid_: Product, article, item

## Time

**Due date**:
The day a **Task** should be done, optionally with a time of day.
_Avoid_: Deadline, date, due

**Overdue**:
A **Task** that is not **Done** and whose **Due date** has passed.

**Reminder**:
A notification that a **Task** is due. Fires at the time of the **Due date**, or at the **Default reminder time** when the Due date has no time. It comes again until the Task is **Done**: for an **Important** Task at the interval the user has chosen, off by default, and for one with a **Recurrence** at each of its next dates, while the Task stays **Overdue**.
_Avoid_: Alarm, alert, notification

**Default reminder time**:
The time of day at which **Reminders** fire for **Tasks** whose **Due date** has no time. 9:00 unless the user changes it.

**Snooze**:
Moving a **Reminder** to later, with "In 1 hour" or "Tomorrow" in its notification, without changing the **Due date**. Until then the Task is silent; after that an **Important** one is reminded of again as before.
_Avoid_: Postpone, later

**Recurrence**:
The rule that gives a **Task** its next **Due date** when it is checked off, for example every Monday. The next Due date is counted from the previous Due date or, if the user has chosen so for a Task without fixed weekdays, from the day it was checked off. Missed dates are skipped: the next Due date always lies in the future, so one check-off is enough however long the Task was left. It can end, on a date or after a number of check-offs; the last check-off makes the Task **Done**.
_Avoid_: Repeat, repetition, series

## Views

**Today**:
The view of all **Tasks** from all **Lists** that are due today or **Overdue**.
_Avoid_: Agenda, dashboard, inbox

**Upcoming**:
The view of all **Tasks** from all **Lists** that are due from tomorrow to seven days from today, grouped by day. What is due today is in **Today**.
_Avoid_: Week, next

**Widget**:
A view of **Today** or of one **List** on the home screen, where **Tasks** can be checked off without opening the app.
_Avoid_: Tile, shortcut

## Entering tasks

**Date phrase**:
The part of a typed title that names a **Due date** or **Recurrence**, such as "tomorrow 6 pm" in "Trash tomorrow 6 pm". It is removed from the title when the **Task** is saved.
_Avoid_: Smart date, natural language date, parsed date

**Quick add**:
The sheet for a new **Task** over whatever app is open, from the quick settings, the app icon's shortcut or the plus of the **Widget**, or filled with a text or link that another app shares. It goes once the Task is saved.
_Avoid_: Popup, overlay, quick entry

## Assistants

**Assistant**:
An AI app on the phone, such as Gemini, that can view open **Tasks** and **Goods** to buy, add, check off and delete them once the user has turned that on. It never gets to read a **Note**.
_Avoid_: Bot, agent, chatbot

## Moving data

**Export**:
Writing all **Lists**, **Tasks** and **Goods** into one iCalendar file at a place the user picks. The file is not encrypted.
_Avoid_: Save

**Import**:
Adding the **Lists** and **Tasks** of an iCalendar file, after a preview. Of a Task or **Subtask** that is already there the version changed last stays. Nothing is ever deleted.
_Avoid_: Restore, load

**Backup**:
A file with the content of an **Export** that the app itself puts into a folder on the phone or into the user's own Koofr, Google Drive or Dropbox, one for each day with changes; the last 7 of each installation are kept. Off until the user chooses one of them. It goes one way only and is no **Sync**.
_Avoid_: Cloud copy, snapshot

**Google backup**:
Android's own copy of the app's **Lists**, **Tasks** and settings in the user's Google account, from which Android fills the app on a new phone. Off until the user turns it on, and only made where Android encrypts it on the phone. It is no **Backup**: the app neither sees nor lists it.
_Avoid_: Android backup, cloud backup

**Restore**:
Picking a **Backup** and running it through the **Import**, with its preview. It adds what is missing, **Tasks** deleted since included, and takes back no later change.
_Avoid_: Recover, roll back

## Sync

**Sync**:
Keeping the **Lists** of a **Sync account** and their **Tasks** the same on the phone and on its CalDAV server. There is no Sync until the user adds a Sync account.
_Avoid_: Backup, cloud

**Sync account**:
The user's access to one CalDAV server, such as the mailbox at their mail provider, set up in cleartasks with mail address and password. Its **Lists** are **Synced lists**; removing it removes them from the phone, not from the server.
_Avoid_: Login, connection, server, profile

**Local list**:
A **List** that exists only on the phone and belongs to no **Sync account**.
_Avoid_: Offline list, device list

**Synced list**:
A **List** that belongs to a **Sync account** and is kept the same as a task list on its server.
_Avoid_: Remote list, online list, calendar

**External list**:
A **List** kept by another task app on the phone, such as OpenTasks or Tasks.org, which cleartasks shows and changes in place without copying it. This is how lists synced by DAVx⁵ reach cleartasks.
_Avoid_: Imported list, foreign list, linked list
