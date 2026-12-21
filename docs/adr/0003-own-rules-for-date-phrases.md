# Own rule files per language for date phrases, no parsing library

Typing "Trash tomorrow 6 pm" should set the due date (version 1.1). Recognition has to run offline in every app language, starting with English and German, and later in all 17. cleartasks uses its own small rule set per language (words for days, months, relative days, times and recurrences, plus the patterns that combine them) instead of a library. Libraries such as Natty or Duckling cover only a few languages, are large or need a server, and would decide which languages we can support.

A title is matched against the rules of the app language and of English, because many people type English time words in any language. Matching all languages at once was rejected: it gives too many false hits, for example the German month "Mai" or the English word "may".
