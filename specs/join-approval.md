# Spec: Approval, admins and removing members

**Status:** partly approved on 2026-12-22. The owner approved asking to join, the squad key leaving the invite, the check number and the request limits, and decided that only the creator and admins may accept or remove people. The choices at the end are waiting for approval. This changes `specs/squads-and-invites.md`, where anyone with an invite joins at once and nobody can be removed.

## What this feature is for

An invite only lets someone **ask** to join. The squad's creator or an admin must accept them first, and can remove people later. If an invite reaches the wrong person, they cannot get in or read anything.

## Who can do what

| | Creator | Admin | Member |
|---|---|---|---|
| Share an invite | Yes | Yes | Yes |
| Accept or decline requests | Yes | Yes | No |
| Remove a member | Yes | Yes | No |
| Remove an admin | Yes | No | No |
| Make someone an admin, or undo it | Yes | No | No |

Nobody can remove the creator.

## What the user sees

**The person joining**

1. Scans the QR code, or opens or pastes the invite link, and enters a name.
2. Taps **Ask to join**.
3. Sees **Waiting to be accepted**, a 4-digit check number and a **Cancel** button. The app can be closed while waiting.
4. Once accepted, the squad opens. If declined, the app says so.

**The creator and admins**

1. The Squad tab shows a dot when someone is waiting.
2. The tab shows, for example, **Ravi wants to join**, the check number **4821**, and the buttons **Accept** and **Decline**.
3. If the person is not next to you, ask them for their number, for example by phone. The same number on both phones means it is really their request. Anyone can type the name "Ravi".
4. Tapping a member offers **Remove from squad**, which asks for confirmation. The creator also sees **Make admin** or **Remove as admin**.

**Everyone** sees **Creator** or **Admin** next to those names. Creating a squad and inviting look the same as now. The warning changes to: "People with this invite can ask to join. The creator or an admin must accept them."

**Someone who was removed** sees **You were removed from this squad**. The squad and its key are deleted from their phone. Their saved treks stay.

## The rules

1. Nobody joins without being accepted. Supabase enforces this and the table above, not only the app.
2. The first answer to a request counts.
3. The invite does not contain the squad key. The key is sent only after someone is accepted, locked so that only that person's phone can open it.
4. **When someone is removed, the squad gets a new key.** The phone that removes them makes it, and sends it to each remaining member, locked for that member's phone. The removed person's old key cannot open anything sent with the new one.
5. Supabase cannot read names or keys. It can see when requests, answers and removals happen, the anonymous IDs involved, and which of them are the creator and admins.
6. Until accepted, a person cannot see the members, their number or any message.
7. A request ends after 24 hours. Each phone can have one waiting request per squad, and a squad can have 10.
8. A squad still holds at most 12 phones. Waiting requests do not take a place. Removing someone frees theirs.
9. Members do not need approval to reconnect. Someone who left or was removed must ask again.
10. If the creator leaves, the longest-serving admin becomes the creator. Without admins, it is the longest-serving member.
11. The creator's and admins' phones look for requests every 5 seconds while the Squad tab is open, and otherwise every 30 seconds while connected.

## When things go wrong

| What happens | What the app does |
|---|---|
| The creator and admins do not have the app open | The request waits, for up to 24 hours |
| No signal when asking, accepting or removing | Says so. Nothing changes, and they can try again |
| Two people answer a request at the same moment | The first answer counts. The other person sees that it was already answered |
| The squad became full | The person who taps Accept is told. The request stays |
| The squad was deleted while waiting | The person asking is told |
| Someone declined or removed asks again | Allowed, but they must be accepted again |
| You ask to join while already in a squad | You stay in your squad while waiting. Once accepted, the app asks before switching |
| A member was offline when someone was removed | Their phone gets the new key when it reconnects, before it sends or reads anything |
| The removed person is offline | Supabase refuses them from that moment. Their app tells them when it reconnects |
| The creator loses their phone or uninstalls the app | Admins can still accept and remove members, but nobody can choose new admins. Without any admin, nobody new can join and a new squad is needed. The app therefore suggests making one admin |

A removed person keeps what their phone already received. No app can take that back.

## How we will test it

**Claude, on the PC:**

- Asking, accepting, declining, cancelling, removing, changing admins, and the creator leaving, with lost signal at each point, using a pretend server.
- Against the real Supabase project: someone not yet accepted cannot join, listen, or read messages or other requests; they cannot accept themselves; a member cannot accept, remove or make admins; an admin cannot remove the creator or another admin; the 13th phone is refused even when two people accept at once.
- After a removal, the removed person's old key cannot open new messages, and Supabase refuses them.
- The invite, everything sent to Supabase and the phone's log never contain a readable squad key or name.
- A request or key that was changed on the way is refused.

**The owner, with both phones (about 15 minutes).** This replaces steps 2 and 3 of the squads test:

1. Create a squad on one phone. Scan its QR code on the other and tap **Ask to join**.
2. Check that both phones show the same number. Tap **Decline**. The other phone should say so.
3. Ask again and tap **Accept**. Each phone should show the other as online.
4. Remove the second phone. It should say it was removed.
5. Ask again with a shared invite and accept. Make the second phone an admin, then leave on the first phone. The second should become the creator.

Admins and members with three or more people are covered by the PC tests, unless the owner has a third phone.

## What the owner needs to do

Run one more block of database commands in the Supabase SQL Editor, as before. Claude will prepare it.

## Not in this feature

- Cancelling an old invite. It only lets people ask.
- Notifications about requests. They are seen only inside the app.
- Short codes to type instead of scanning or pasting.

## Choices to approve

1. **Only the creator chooses admins,** and only the creator can remove an admin.
2. **Every member can share the invite,** because it only lets people ask.
3. **If the creator leaves, someone else becomes creator automatically** (rule 10).
4. **A new squad key after each removal** (rule 4).
