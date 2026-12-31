# Spec: Less code, shared parts and shorter functions

**Status:** approved by the owner on 2026-12-31, all five answers as recommended, and built. What was left as it is, and why, stands under "What was left".

## What this feature is for

Some parts of the screens were built more than once, by different features. Each of them gets one shared version. Then a change is made once and is right everywhere, and new screens start from ready parts.

On 2026-12-31 the owner asked for more than that, and for shorter functions. So all lines were counted.

**Where the 52,631 lines of the app are** (without 35,266 lines of tests):

| What | Lines |
|---|---|
| Code | 27,268 |
| `import` lines, which only say which parts a file uses | 9,746 |
| Lines with only a closing bracket | 6,023 |
| Empty lines | 5,011 |
| Comments, which say why something is as it is | 4,583 |

**What can go:**

| Step | Fewer lines in the app | Kind |
|---|---|---|
| Shared parts (part 1) | about 300 to 400 | estimate |
| Shared text styles (part 3) | about 200 to 250 | estimate |
| Unused code and pictures (part 4) | about 40 | counted |
| Short `import` lines (part 5) | about 4,500, and 2,000 in the tests | calculated |
| Shorter functions (part 6) | none, perhaps a few more | |

Together about 5,000 lines, or 10%. Nine tenths of that are `import` lines. The code that does something gets only about 2% shorter, because it has few copies: only 137 lines stand in the app twice in blocks of six lines or more.

## What the user sees

Almost nothing. Texts, places and behaviour stay as they are. The only differences are the small ones in question 1.

## The rules

**Part 1: the ordinary screens**

1. **Delete or keep?** History and offline maps use one question. The question in the emergency contacts takes only its two buttons from it.
2. **Two answers beside each other.** Trek and Squad have their own versions. They become one.
3. **First letter instead of a picture.** Squad has two versions besides the shared one. One remains.
4. **Empty pages with a mountain drawing** in History and offline maps become one.
5. **A name with a figure at its end**, such as a month with its total: History and offline maps share one.
6. **Lists to choose from** in Profile (mode, light or dark, photos), and their sheets, share one.
7. **The box with a tick:** Trek has two versions. One remains.
8. **Titles, texts and cards in sheets:** Trek and Squad share them.
9. **Rows with a sign and a title** in the menus of Squad become one.
10. **"What is on its way out takes no touch"** exists five times, in History, Profile, Squad and twice in Trek. It becomes one, except where the one in the Trek sheet works differently.
11. **Small helpers:** when text counts as large, dates as text, the arrow at the end of a row, opening a photo safely, and the settings of a map.

**Part 2: order in the Squad folder**

12. The 55 files of the Squad screens lie in one folder. They move into `list`, `details`, `chat`, `photos` and `talk`, as in the code map. Only their place changes.

**Part 3: shared text styles**

13. About 150 texts say again and again which style and colour they have, over several lines. The most frequent kinds, such as the small grey text below a title, get a short name in the shared parts.

**Part 4: unused things**

14. Two database questions and one check that the app itself never uses go away, or move to the tests that use them. So do five pictures: `ic_location`, `ic_person_add`, `ic_play`, `ic_scan` and `ic_share`.

**Part 5: short import lines**

15. A file that uses three or more parts of one package names the package once. This is done by a script. Where two packages have a part with the same name, the full lines stay. The style check gets a new rule that allows it.

**Part 6: shorter functions**

16. 39 functions are longer than 60 lines. The longest are the chat page (256), the page of a trek (203) and the Trek tab (182). They are divided into parts with a clear name each, where such a part exists. The aim is at most about 80 lines, and it is an aim, not a rule: a plain list of cases, such as the message format, stays whole.
17. The SOS button and the connection to the server are not divided.

**What stays as it is**

18. **The SOS pages.** They have their own buttons, warning lines and cards, about 40 to 50 lines. See question 2.
19. **The pauses between tries when a message or an SOS cannot be sent**, and **the encryption.** They look alike, but a mistake there is dangerous and saves only about 15 lines.
20. Parts that look alike but do different jobs, such as numbers with one or two digits after the point.
21. If a shared version would be longer or harder to understand than its copies, the copies stay, and the report says so.

## When things go wrong

| What happens | What we do |
|---|---|
| A test fails | The change is repaired or taken back. No test is made weaker |
| A screen looks different in a way that was not approved | The change is taken back |
| Another feature is built at the same time | This one waits or is adapted, because it touches many files |

## How we will test it

**Claude, on the PC:** all automatic tests before and after, the style and Android checks, and a build of the app. Pictures of the changed screens before and after, light and dark, with normal and large text, laid over each other. At the end the lines are counted, and the report says the real number.

**The owner, on a real phone (about 5 minutes):**

1. Open each tab once.
2. In History, open a trek, tap **Delete** and then **Keep**.
3. In Profile, change light or dark, and change it back.
4. In Squad, open a chat, hold a message, and close the menu.
5. Open the details of a squad.

## What was left

- **Two answers beside each other (rule 2).** Trek has the main button first and Squad has it last. One version would move buttons, so both stay.
- One of the two database questions of rule 14: tests use it to look at the storage.
- The ring that slides in Squad and the mark in Profile look alike, but move differently.
- `MapAndSheet.arrange` stays whole, because it also places the SOS button. So do the message format and the parts list of the app.

- **SOS pages, and what looks like them elsewhere.** They wait for the SOS test between two real phones.

## What came after

The owner then asked for the shortest and simplest code that a beginner can follow, so every part of the app was gone through once more. Functions were divided where a part has a clear name, and inputs that belong together became one group. The chat page takes 9 inputs instead of 18, and the Trek tab 6 instead of 25. This saved only about 240 lines, because names, comments and heads of functions need lines too.

Together the app has 47,970 lines instead of 52,642, and the tests 33,559 instead of 35,266. The longest function has 113 lines instead of 256.

## Not in this feature

New functions, a new look, a faster app, or changes on the server.

## Choices that need approval

1. **Small differences.** Where two copies differ a little, such as the size of a letter by a dot or two, may the shared version win? Recommended: yes. The box with a tick would everywhere be the one that changes its colour softly.
2. **SOS pages.** Leave them alone? Recommended: yes, until the SOS test between two real phones has passed.
3. **The Squad folder.** Sort it (rule 12)? Recommended: yes. It makes the next changes easier to find, but saves no lines.
4. **Short import lines (rule 15).** Recommended: yes, if shorter files are the goal. It is the only step that saves thousands of lines. It does not make the app simpler, smaller on the phone or faster, and one sees less easily where a part comes from.
5. **Shorter functions (rule 16).** Recommended: yes, one screen after the other, the chat page first. It makes the code easier to change, but saves no lines.

**Not recommended:** deleting comments or empty lines. That would save up to 9,600 lines, but the comments keep the reasons for decisions, such as limits of Android, and without them old faults come back.
