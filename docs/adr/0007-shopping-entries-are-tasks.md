# The entries of a shopping list are tasks

From version 1.4 a list can be a shopping list. Its entries are rows of the same `tasks` table as all other tasks, with a department and without due date, note, subtasks and tags. Only the list knows its kind. Accepted on 25.12.2026.

This way checking off, undo, swiping, search, the widget, export and import work for entries without a second version of each. What is special about goods lies in two places: `core/shopping` knows quantities, words and departments, and `ShoppingStore` keeps every good on a list once.

What has been bought before is a table of its own, `goods`, keyed by the name without its quantity. It outlives the entries, so that a good can be suggested after its entry is gone.

## Considered Options

- **A table for entries:** rejected, every view and action over tasks would have to know both.
- **Subtasks of one task called "Shopping":** rejected, a task has at most 100 subtasks and they have no order by department.
- **Letting a list change its kind later:** rejected, due dates and notes would be lost or stay hidden.

## Consequences

- Code that goes over all tasks must ask for the kind of the list where dates, tags or clean-up are concerned. Clean-up leaves shopping lists out.
- The key of a good depends on the words for quantities in the language of the app. After a change of language "2 cans of beans" may be remembered anew.
- In the exported file an entry is an ordinary `VTODO`, which other apps can read. The department and the kind of the list are `X-CLEARTASKS-` fields.
