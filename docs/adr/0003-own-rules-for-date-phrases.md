# Own rule files per language for date phrases, no parsing library

Typing "Trash tomorrow 6 pm" should set the due date (version 1.1). Recognition has to run offline in every app language, starting with English and German, and later in all 17. cleartasks uses its own small rule set per language (words for days, months, relative days, times and recurrences, plus the patterns that combine them) instead of a library. Libraries such as Natty or Duckling cover only a few languages, are large or need a server, and would decide which languages we can support.

A title is matched against the rules of the app language and of English, because many people type English time words in any language. Matching all languages at once was rejected: it gives too many false hits, for example the German month "Mai" or the English word "may".

## Addendum, version 1.3: 15 more languages

Every rule file fills the same structure (`PhraseRules`): patterns with what they mean, parts of the day, words that veto a match, and spellings that count as the same. What the languages have in common stays in `DatePhrase.kt`.

- **No spaces between words.** In Chinese a phrase may start and end in the middle of a run of characters, so a language says whether it is `spaced`. Without spaces only digits have to end where a match ends, and nothing is put into the gap that a phrase leaves.
- **Spelling.** Before matching, letters are brought to one form per language: digits of its own script, missing accents where no other word results, the Turkish I.
- **When in doubt, nothing.** No native speaker checks the rules, so a word that can mean something else only counts with an addition that settles it, and full hours from 1 to 12 only with a part of the day.
- **A lost day takes its time along.** Where a day is named but not understood, a time in the same title counts for nothing, as it would mean today. German and English stay as they were in 1.2 and still take the time.
- **Two engines.** Android reads regular expressions with ICU, unit tests with the JVM. The tests of the rules are in `src/sharedTest` and run on both. They have to: a look-behind without a fixed limit passes on the JVM and crashes on Android.
