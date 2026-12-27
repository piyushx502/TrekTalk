# Spec: Photos in their own Supabase project

**Status:** upcoming, not started. On 2026-12-27 the owner agreed to keep this plan for later. The detailed spec and its approval come before any code. It belongs to wish 21 of [spec 0024](0024-the-28-wishes.md).

**Yes, we can, and I recommend it.** Photos can then never use up the room or the monthly data that SOS, text and voice need.

## How it will work
- The main project keeps people, squads, SOS, text, voice, and the small note "here is a photo".
- A second project keeps only the locked photo files. It has no names, no squads and no keys, and cannot open a photo.
- The phone asks the main project for permission. A small program there checks that the person is in the squad, and gives a link that works for a few minutes.
- The phone sends or loads the photo with that link, directly to or from the second project.
- The second project's secret key stays on the server, never in the app or on GitHub.

## Room on the free plan (checked on Supabase's pages on 2026-12-27)
- The second project must be in **its own organization**. In the same one, both would share the 1 GB for files and the 5 GB of data a month.
- 1 GB holds about 3,300 photos of 300 KB, for all users together.
- 5 GB a month is about 1,500 photos, if 11 others load each one.
- You may have 2 active free projects in all. If the old TrekTalk project is still active, it takes one of the places.

## Steps
1. You: check in Supabase how many projects are active. Then create the organization and the project, in Mumbai. I give you each click.
2. I write the detailed spec, and you approve it.
3. I build the permission program and the total limit. Nothing limits a single person or squad.
4. I build the app part: larger photos, one after another, and waiting without signal as today.
5. Photos are deleted after 15 days, and also with **Delete for everyone** or when a squad is deleted.
6. I test on the PC: strangers get no link, old links fail, and an SOS leaves at once while many photos wait.
7. I ask you before anything goes on the real servers. The server part comes first, then the app.
8. You test between both phones.

## Good to know
- Old photos stay where they are and disappear after 15 days. Nothing is moved.
- Phones with an old version cannot show the new photos, so update both phones.
- A free project is paused after a week without use. Then only photos stop until you start it again. SOS, text and voice go on.
- If the second project is full or down, photos wait and the app says so.
- The privacy policy must name the second storage place.

## Your decisions
- Is a second organization with its own project all right for you? Recommended: yes.
