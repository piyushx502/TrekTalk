# Emergency contacts and sliding between tabs

**Status:** approved by the owner on 2026-12-28, with all three recommendations below (wishes 10, 14 and 25 of `0024-the-28-wishes.md`). In a pull request of its own after number 24.

## 10. Several emergency contacts

**What the user sees**

- **Emergency contacts** in Profile is a list. **+** adds one more, up to 5. Each has a number and, if wanted, a name. Each can be changed, removed and moved up or down.
- The contact saved today is the first one after the update. Nobody has to enter it again.
- During an SOS, the SOS page shows for each contact: **Sending**, **Sent** or **Not sent**, with a button to text by hand.

**Rules**

- The SOS to the squads never waits for a text, as today.
- All contacts get the text one right after the other, in the order of the list. If one number does not work, the others do not wait for it.
- Nobody gets the same text twice, also if the app is closed in between.
- Tries that fail are repeated. All contacts together stay below 30 texts in half an hour, because Android stops and asks above 30. Android's own source counts them in one minute and counts each part of a long text; half an hour is the safe side, because a phone maker can change it. Whoever has got nothing yet comes first.
- **I am safe** goes only to those who got the SOS text.
- Each text costs what the phone plan says. Each person gets up to three for one SOS: help, the position if it was missing, and safe. The page says so when a second contact is added.
- If a contact is changed or removed during an SOS, the others are not touched.

## 14. Choosing a contact from the phone

- Next to typing a number stands **Choose from contacts**. It opens the phone's own contact list, and the chosen name and number are filled in.
- TrekTalk sees only the one person who is chosen. It needs no access to all contacts, so Android asks nothing. Today the app does not ask for contacts at all, and that stays so.
- If the phone has no contact list, only typing is offered.

## 25. Sliding between tabs

- A slide to the side opens the next tab, and the container in the bar follows the finger. A short, quick swipe is enough. Tapping still works.
- **No sliding** on a map, inside a chat, in an open page or sheet, while SOS or Talk is held, or where something else moves sideways, such as the months in Profile and swipe to reply.
- So nobody slides away from the Trek tab, because it is a map. There the bar is tapped. Sliding to it works. *(Changed by `0038-sliding-from-trek.md`: only the map itself does not slide.)*
- With the phone's animations off, the next tab is there at once.

## When something goes wrong

| What | What happens |
|---|---|
| No signal | Tries go on by themselves. The page shows **Sending** for each contact |
| No permission for texts, or no SIM card | A button for each contact opens the message by hand, as today |
| The app is closed during an SOS | It goes on where it was, for each contact |
| The same number twice, also once with +91 and once without | It is not added a second time, and nobody gets a second text |

## How we test it

- Automatic: the old contact becomes the first; the order; one bad number holds up nobody; the limit of 30 with 5 contacts; closing the app at every step; no text twice; sliding on every tab and every place without it.
- On the phone: SOS texts are tested only with numbers of people who know about it, and never with 112.

## Choices, all approved as recommended

| | Question | Recommendation |
|---|---|---|
| 1 | At most 5 contacts? | Yes. More would cost more and reach Android's limit |
| 2 | **I am safe** only to those who got the SOS text? | Yes, as today |
| 3 | No sliding on the Trek tab? | Yes, or it would move the map and the tab at once |
