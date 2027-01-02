# Spec: More bug fixes

**Status:** asked for by the owner on 2027-01-02. Built, and the automatic tests pass. Not yet tested on real phones. No file has to be run on the server.

## What this is for

Five agents read the whole app and looked for bugs. Each bug below was checked again in the code, and has a test that failed before the fix, except where it says so. Nothing else looks or works differently.

## SOS and safety

1. **A closed phone stays reachable.** When Google Play services was away for a moment, for example during its own update, the app took the phone's address back, and could leave it so for up to a week. Now the address stays, and the app tries again after 30 seconds, then less often.
2. The same happened when the keys of the squads could not be read at a start. Now the address stays.
3. When Google gave the phone a new address, the app could begin again and again, and the server never got it. Now it is set at the first try.
4. **The fast version for real phones cannot be built without the Firebase file.** One was built without it on 2027-01-01, and a phone with it hears of no SOS while the app is closed. No automatic test: the build itself stops.
5. **A chosen emergency number never becomes another one.** From `022 1234 5678,101` the extension is left out, and from `+44 (0)20 7946 0958` the zero. Digits of other scripts count too. A number that was saved earlier is not changed: whoever has an extension or `(0)` in it chooses it again.

## Treks

6. **A trek that was started during an SOS goes on** if Android closes the app. Before, the rest of the walk was not recorded, and nothing said so.
7. With full storage, starting a trek during an SOS no longer ends the measuring of the position for the squad.
8. With full storage, a trek with the squad no longer closes the app. The squad is told as soon as there is room.
9. If the clock of the phone is slow by 1 minute to 2 days, the trek is no longer too long by that much.
10. **Resume** of an offline map works after an error. No automatic test, because the map library does not run in them.

## Squads

11. Whoever asks to join a second time, and loses the answer, still gets into the squad.
12. Asking for a squad that let this phone in a moment ago no longer takes it out again.
13. Whoever leaves a squad during a trek is not on that trek when they come back.

## Chat, voice and pictures

14. With full storage, the chat no longer closes the app. A text that was not sent goes back into the field, and the app says "Your phone's storage is full. The message was not sent." A photo, a place or a recording stays and can be sent again.
15. A search result opens at its message in a long chat too.
16. An older message that arrives late counts as read when the chat is open at the end.
17. **Save all and leave** stays open if another photo arrived meanwhile.
18. After a fault of the loudspeaker, the next live talk is heard.
19. A profile photo from the camera that was never used is deleted after a day.

## Looked for, but not found

- Why the SOS of 2026-12-28 did not reach the closed phone. Points 1 to 3 are possible causes, but none is proven.
- Why the app once closed inside the map library during quick tab changes.
