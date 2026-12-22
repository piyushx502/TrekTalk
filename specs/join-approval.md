# Spec: Approving new members

**Status:** waiting for the owner's approval. Requested by the owner on 2026-12-22. Changes `specs/squads-and-invites.md`, where anyone with an invite joins at once.

## What this feature is for

An invite only lets someone **ask** to join. A person already in the squad must accept them first. If an invite reaches the wrong person, they cannot get in or read anything.

## What the user sees

**The person joining**

1. Scans the QR code, or opens or pastes the invite link, and enters a name.
2. Taps **Ask to join**.
3. Sees **Waiting for a squad member to accept you**, a 4-digit check number and a **Cancel** button. The app can be closed while waiting.
4. Once accepted, the squad opens. If declined, the app says so.

**The people in the squad**

1. The Squad tab shows a dot when someone is waiting.
2. The tab shows, for example, **Ravi wants to join**, the check number **4821**, and the buttons **Accept** and **Decline**.
3. If the person is not next to you, ask them for their number, for example by phone. The same number on both phones means it is really their request. Anyone can type the name "Ravi".

**Creating a squad and inviting** look the same as now: a QR code and **Share invite**. The warning changes to: "People with this invite can ask to join. Accept only people you know."

## The rules

1. Nobody joins without being accepted. Supabase enforces this, not only the app.
2. Any member can accept or decline. The first answer counts.
3. The invite no longer contains the squad key. The key is sent only after someone is accepted, locked so that only that person's phone can open it.
4. Supabase cannot read the name in a request or the squad key. It can see that a request was made, when, and which anonymous ID answered it.
5. Until accepted, a person cannot see the members, their number or any message.
6. A request ends after 24 hours. Each phone can have one waiting request per squad, and a squad can have 10.
7. A squad still holds at most 12 phones. Waiting requests do not take a place.
8. Members do not need approval to reconnect. Someone who **left** must ask again.
9. The app looks for requests every 5 seconds while the Squad tab is open, and otherwise every 30 seconds while connected.

## When things go wrong

| What happens | What the app does |
|---|---|
| No member has the app open | The request waits, for up to 24 hours |
| The person asking has no signal | Says so. They can try again |
| A member taps Accept without signal | Says so. The request stays, so they can try again |
| Two members answer at the same moment | The first answer counts. The other member sees that it was already answered |
| The squad became full | The member who taps Accept is told. The request stays |
| The squad was deleted while waiting | The person asking is told |
| Someone declined asks again | Allowed. Members can decline again |
| You ask to join while already in a squad | You stay in your squad while waiting. Once accepted, the app asks before switching |
| Someone was accepted by mistake | They have the squad key and cannot be removed. Create a new squad |

## How we will test it

**Claude, on the PC:**

- Asking, accepting, declining, cancelling, expiry and lost signal at each point, using a pretend server.
- Against the real Supabase project: someone with a valid invite who was not accepted cannot join, listen, or read messages or other requests; they cannot accept themselves; the 13th phone is refused even when two members accept at once.
- The invite, everything sent to Supabase and the phone's log never contain a readable squad key or name.
- A request or key that was changed on the way is refused.

**The owner, with both phones (about 10 minutes).** This replaces steps 2 and 3 of the squads test:

1. Create a squad on one phone. Scan its QR code on the other and tap **Ask to join**.
2. Check that both phones show the same number. Tap **Decline**. The other phone should say so.
3. Ask again and tap **Accept**. Each phone should show the other as online.
4. Leave on the second phone, then ask again with a shared invite. It should need approval again.

## What the owner needs to do

Run one more block of database commands in the Supabase SQL Editor, as before. Claude will prepare it.

## Not in this feature

- Removing a member, or cancelling an old invite.
- Notifications about requests. They are seen only inside the app.
- Short codes to type instead of scanning or pasting.

## Choices to approve

1. **Any member can accept.** If only the creator could, nobody could join while the creator has no signal.
2. **The squad key leaves the invite.** This changes a decision in the plan. Without it, someone with a leaked invite would hold the key even if they were declined.
3. **The 4-digit check number,** because names can be faked.
4. **Requests end after 24 hours,** with at most 10 waiting.
