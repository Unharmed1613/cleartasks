# The widget uses RemoteViews, not Glance

Glance would let us write the widget in Compose like the rest of the app. But Glance brings WorkManager along, and with it permissions in the manifest that cleartasks does not need, the network state among them. cleartasks promises to have no network code before the sync. So the widget is made of `RemoteViews`, which are part of Android, with XML layouts, as in cleardays (cleardays ADR 0003). `androidx.core:core-remoteviews` fills its scrolling list; it adds no permission.

## Checking off

A tap in a list row of a widget can only start one kind of target. Rows have to open the app as well as check off, so both go through `WidgetTapActivity`, which shows nothing and ends at once. The row of a task just checked off stays for nine seconds with "Undo". Not ten: ten seconds after the tap Android freezes the process of the app, and the row would never go away.

## Time passing

The widget changes at midnight and when a task becomes overdue. We set an inexact alarm with a window of ten minutes that does not wake the phone: a sleeping phone shows the widget to nobody, and the alarm comes as soon as it wakes up.

## Consequences

- Colors, sizes and texts are set by hand in `WidgetViews.kt`; Compose components cannot be reused.
- While the phone is awake, the widget may be up to ten minutes behind at midnight or when a task becomes overdue. The app itself is not.
- A widget shows at most a fixed number of tasks, because Android limits how much may be handed to the home screen; the rest is a tap away in the app.
