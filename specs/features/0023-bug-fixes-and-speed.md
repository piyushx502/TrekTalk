# Spec: Bug fixes and speed

**Status:** approved by the owner on 2026-12-26: part 1 with the full check of every file, and part 2 with all 28 points and the recommended answers to A to E. Built and tested on the PC and the virtual phone, not yet on real phones. In point 20 the jump is fixed, the standstill is not.

**Added on 2026-12-27,** after the owner said yes to the faults that were left: a map picture that takes more than 10 seconds no longer closes the app; History without signal no longer fills the memory; with full storage the SOS page is shown and the emergency contact gets the text, once; whoever left a squad during their SOS and is back in it can tell it again.

## What this feature is for

Find and fix real bugs, and make the app faster, lighter on battery and data, and simpler inside. Nothing looks or works differently, except that what is wrong or slow gets better. SOS and lost treks come first.

## The size of the work

About 340 files with 45,600 lines, or about 570,000 tokens to read once (measured on 2026-12-26, without tests).

## Which agents do what

| Stage | Agents | Model | Work |
|---|---|---|---|
| 1. Read | 10 | Haiku, lowest effort | Each reads one area, for bugs and for waste at the same time. Every file gets the mark **suspicious** or **looks fine** |
| 2. Check | 5 | Sonnet | Prove or reject each suspicion, and read again every file that "looks fine" |
| 2. Check what must never fail | 2 | Opus, medium effort | Read SOS, recording, and the sending of messages again themselves, whatever Haiku said |
| 1 to 3. Tab bar | 1 | Opus, medium effort | Finds out why the movement of the tabs lags, and fixes it after the yes |
| 3. Fix | 5 | Opus, medium effort | Each has its own files, and does the bugs **and** the speed there |
| 4. Last check | 1 | Opus, medium effort | Only checks everything together, and changes nothing |
| All the time | 2 | Sonnet, medium effort | The orchestrators. One leads reading and checking, the other leads fixing, speed and the tab bar. They collect the reports of the other agents, remove what was found twice, sort by importance, and send one short report to the reporter |
| All the time | 1 | Haiku, lowest effort | The reporter: gets the reports of the two orchestrators, and keeps the list of files, bugs and costs in `docs/optimization-report.md` |

That is 27 agents in all, at most 14 at the same time. Reports go from the agents to the orchestrators, then to the reporter, then to the owner. The main session starts the agents, runs the tests, and passes the reporter's news on to the owner after every stage.

The ten areas: SOS; recording and the Trek tab; squads and network; chat behind the screens; voice and notifications; squad screens; shared design; app frame and offline maps; History and Profile; server.

## When a file is done

1. Haiku says it looks fine, and Sonnet (or Opus for what must never fail) agrees after reading it: **done**.
2. Something is wrong or slow: Sonnet or Opus proves it, Opus fixes it, the tests pass, and the last check agrees: **done**.
3. A suspicion that nobody can prove is written down as unproven. It is not fixed and not called a bug.

## What it will probably cost

Estimates, not promises. The number of bugs is not known yet, and it decides stage 3.

| Stage | Tokens | Time for the agents |
|---|---|---|
| 1. Read | about 1.0 million, Haiku | 5 to 10 minutes |
| 2. Check | about 0.8 million Sonnet, 0.3 million Opus | 5 to 10 minutes |
| Tab bar | about 0.2 million, Opus | beside the others |
| 3. Fix | about 0.8 million, Opus | 10 to 25 minutes |
| 4. Last check | about 0.2 million, Opus | about 5 minutes |
| Orchestrators | about 0.3 million, Sonnet | beside the others |
| Reporter | about 0.1 million, Haiku | beside the others |
| **Together** | **about 3.7 million: 1.1 Haiku, 1.1 Sonnet, 1.5 Opus** | **about 25 to 50 minutes** |

- Not in the time: the tests on this PC and on GitHub, and waiting for the owner's answers. The first full test run is measured, and its time goes into the report.
- Agents read some text several times. Such repeats are not counted here, and can make the number on the bill higher.
- After each stage the report compares the real numbers with these. **If a stage needs more than one and a half times its estimate, the work stops and the owner is asked.**

## The load on this PC

- The agents think on Anthropic's computers, so they hardly load this PC. The app's build and tests do, and a virtual phone.
- Only one build runs at a time, and never together with a virtual phone.
- If less than 6 GB of the 32 GB memory is free, or the owner says the PC is slow, the agents move to the cloud, if this account offers that. Otherwise fewer work at once.
- Cloud agents get only what is on GitHub. The private files with the keys never leave this PC.

## The lag in the tab bar

- First measured, then changed. From reading alone there are two suspects, and neither is proven: the new page is built at the very moment the movement begins, above all the one with the map, and the bar works out its whole shape again for every picture.
- The speed, the way and the look of the movement stay exactly as they were approved.
- The measurement counts late pictures while changing tabs, before and after, on a virtual phone. How it feels can only be judged by the owner on a real phone.

## The rules

1. Nothing makes an SOS slower or harder. The server job that runs every minute stays.
2. No new functions, no removed ones, no changed look without asking.
3. Every bug needs a concrete situation that goes wrong, and where possible a test that fails before the fix.
4. "Slow" is said only with a number: how often something runs, on how much, or how long it takes.
5. Two agents never change the same file.
6. No change of code before the owner's yes to part 2.
7. One commit and one pull request. Only the owner merges.

## When things go wrong

| What happens | What we do |
|---|---|
| A fix breaks a test | It is repaired or taken out. A test is never weakened to make it pass |
| An agent stops or gives a poor answer | Its area is done again, once. After that the main session does it |
| Something needs a change on the real server | It is prepared and tested on the PC, and the owner is asked first |
| Two fixes get in each other's way | SOS wins, then recording, then the rest |

## How we will test it

**Claude, on the PC:** all automatic tests before the first change and after the last one, new tests for the fixed bugs, the style checks, and the measurement of the tab bar.

**The owner, on real phones:** a short list at the end, with only what was changed.

## What the owner needs to do first

Nothing.

## Choices that need approval

1. The agents and the estimated cost above.
2. Use of **one virtual phone** on this PC to measure the tab bar. Recommended, because otherwise nobody can show that the lag got better.

# Part 2: what was found, and what gets fixed

Every file was read twice. Many first suspicions turned out to be wrong and are not listed. Only the crash (number 1) and the times of the tab bar were seen on a virtual phone. The rest was read in the code, and gets a test that fails first wherever that is possible.

"Risk" is the risk of the repair, not of the bug.

## SOS and lost treks

| | What is wrong, and what you would notice | Risk |
|---|---|---|
| 1 | **Going back from the page of a finished trek crashes the app** (tried: it happens). During a recording, that cuts the recording and the squad off until Android starts them again | low |
| 2 | If the phone's clock was fast and is then corrected, the sign-in is not renewed. An SOS can neither be sent nor arrive live, for hours or a day | medium |
| 3 | With full storage, the app closes at the moment of the SOS. After the repair it keeps trying | low |
| 4 | One failed question to the server cuts a squad connection that still works. An SOS then waits for a new one | medium |
| 5 | After connecting, a new squad picture is loaded before an SOS may leave: up to 10 seconds with weak signal | low |
| 6 | If Android restarts the app unseen, it waits 5 seconds for nothing before it connects | low |
| 7 | "I am safe", tapped with weak signal and without a trek, can stay on the phone when it is locked. The others still see an open SOS | low |
| 8 | Removed from a squad and accepted again during an SOS: **Tell my squad** does nothing | low |
| 9 | Turning the phone while holding SOS stops the hold without a word. After the repair the screen does not turn as long as SOS is held | low |
| 10 | **Allow** (location) on the own SOS page does nothing if Android no longer asks. After the repair it opens the phone's settings | low |
| 11 | In a rare case an alarm shows the name of the person of an earlier alarm | low |
| 12 | With full storage, the app closes during a trek, again and again. After the repair it keeps the points in memory and saves them as soon as it can | low |
| 13 | **Finish trek** tapped right after **Continue**: new points go into the finished trek, and the next start does nothing | low |
| 14 | A recording can stop without the promised notification | low |

## Smaller bugs

| | What is wrong | Risk |
|---|---|---|
| 15 | Turning the phone stops a voice message that is being recorded | low |
| 16 | A tapped notification is forgotten if the phone is turned while the app starts | low |
| 17 | The sheet on a trek page jumps to its end if a finger catches it on its way | low |
| 18 | In the details of a squad, the own battery can be hours old | low |
| 19 | When a photo is taken out before sending, its picture is seen for a moment in the wrong place | low |

## Speed, battery and data

| | What gets better | Risk |
|---|---|---|
| 20 | **Tab bar:** no jump any more after a standstill. Then the standstill itself: up to 0.6 seconds when leaving the Trek tab. Its cause is measured first, then repaired | low, then not known yet |
| 21 | Every sign of life of a member builds all notifications again, twice, also with a closed app during a trek | low |
| 22 | Every look at the server writes unchanged members and squads again, and wakes everything that shows them | low |
| 23 | The clock and the own position behind the map run twice, and on every tab | low to medium |
| 24 | The connection of the trek's squad is read from a small source of its own (the owner's candidate) | low |
| 25 | During a trek, each GPS point is sorted out three times instead of once, and an open finished trek is read again for nothing | low |
| 26 | The route of a finished trek and the totals in Profile are worked out in the background, so the screen does not wait | low |
| 27 | Offline maps read the position every 3 seconds, and draw the list again for every small step of a download | low |
| 28 | Chat: talks that were heard are marked again and again, "Read by" goes on after its menu closed, saving a photo reads it twice, and zooming a photo draws too much | low |

## Left as it is, on purpose

- **An SOS while only the live connection is blocked.** It is stored only after that connection stands. A second way of sending in the most important code needs its own spec and its own tests. Recommended as the next step after this one.
- **Very long chats** are read again as a whole for every change. This needs a design of its own.
- **The route line on the map** is built again for each point. The repair is larger than its proven use.
- The server: nothing has to change.
- About 15 small things whose repair is not worth its risk.

## Choices that need approval

| | Question | Recommended |
|---|---|---|
| A | Tab bar: if the phone is held up, may the movement end later by just that time, instead of jumping? Without a hold-up nothing changes | Yes |
| B | If the clock was fast at the start of a trek, may the first GPS point count as the start? Otherwise its time and pace are wrong | Yes |
| C | May a wrong first GPS point be left out of the line? This can also change the highest place and the picture of old treks. All points stay saved | Yes |
| D | GPX files leave out doubtful points, but the plan says they are inside. Correct the plan, or put them into the file? | Correct the plan |
| E | In a squad that was deleted, hide **Reply** and the reactions, which do nothing there? | Yes |

## What it has cost, and what comes

Used until now: about 4.1 million tokens (1.9 Haiku, 1.6 Sonnet, 0.6 Opus). Still to come: about 2.1 million, nearly all Opus. Together about 6.2 million, as announced for the full way.
