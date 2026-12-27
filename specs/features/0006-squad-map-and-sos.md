# Spec: Squad map and SOS

**Status:** approved by the owner on 2026-12-22.

**Changed since:** [Spec 0014](0014-several-squads-and-safe-sos.md) changes the SOS button to a red pill, asks for 5 seconds without a trek, and sends an SOS to one squad, to all squads or only to the emergency contact. Since [spec 0019](0019-notifications.md) an SOS can also reach a closed app.

## What this feature is for

See where the others are, and call the squad for help in an emergency.

## What the user sees

**On the map (Trek tab)**

- A marker for each member with name and direction. Tapping it shows battery, distance from you and **seen 12 min ago**.
- Markers fade after 2 minutes without news and turn grey after 10. They never disappear without a reason, because the last known place matters.

**Sending an SOS**

1. A red **SOS** button on the Trek and Squad tabs. Hold it for 3 seconds; a ring fills up and the phone vibrates.
2. A red screen shows one of these, and never anything vaguer:
   - **NOT SENT, still trying**
   - **Sent. Nobody has answered yet**
   - **Ravi has seen it**, with every name
3. **Call 112** and **Text my emergency contact** are always on this screen. After 30 seconds without being sent, they become the largest buttons.
4. **I am safe** ends the SOS, after a confirmation.

**Receiving an SOS:** a loud alarm and vibration, also on silent, with the name, place on the map, distance, time and battery. **I have seen this** stops the alarm and tells the person.

**Settings:** an emergency contact's phone number. It stays on this phone.

## The rules

1. **Your position is shared only while you are in a squad and recording a trek**, or during your SOS. The app says so on the Squad tab. Finishing the trek stops it.
2. Positions are sent as often as they are recorded: about every 12 seconds in Endurance, 3 in Performance.
3. An SOS is saved on the phone before anything is sent. Only with full storage the text to the emergency contact goes out before. It continues after the app is closed or the phone restarts and TrekTalk is opened.
4. **An SOS also starts recording a trek** if none is running, so the phone keeps its position and connection with the screen locked.
5. It is sent every 30 seconds with the newest position until you end it, and every 2 minutes after the first answer.
6. An SOS is also stored on Supabase for 24 hours, so phones that were offline get it. One older than 10 minutes is shown as **old SOS** and does not sound the alarm.
7. **Sent** means stored on Supabase. Only a name means that a person has seen it.
8. The app opens the phone's dialler or message app with 112 or the text filled in. **You** press call or send. The app never does this by itself.
9. The SOS screen says: "This does not replace emergency services."

## Important limit

**Until spec 0019:** a phone receives an SOS only while TrekTalk is on its screen or it is recording a trek. Everyone should therefore record during a trek. The Squad tab reminds people who are not recording. Alerts to a closed app would need Google's notification service, which is not part of this plan.

## When things go wrong

| What happens | What the app does |
|---|---|
| No signal | **NOT SENT, still trying**. Retries at least every 16 seconds, as long as it takes |
| No position yet | Sends the SOS without one, or with the last known one and its age. Adds the position when it is found |
| You are not in a squad | The SOS screen says nobody will receive it and offers 112 and the text at once |
| No emergency contact is set | The text opens without a number |
| The SOS was pressed by mistake | **I am safe** tells everyone it is over |
| The person who sent it is removed from the squad | The alarm already shown stays until someone closes it |
| Volume is at zero | The alarm uses the alarm volume and raises it. Android's Do Not Disturb may still block it, depending on its settings |
| Android stops TrekTalk | The SOS continues when Android restarts it or the app is opened. The battery setting must be **No restrictions** |

## How we will test it

**Claude, on the PC:** SOS saved first, retries, restarts at every point, answers, ending, old and repeated SOS; markers and their ages; positions stop with the trek; two simulated phones through the real Supabase project.

**The owner, with both phones. Never call 112 as a test:**

1. Walk apart while both record. Each phone should show the other moving.
2. Send a test SOS with the other phone locked and on silent. Then tap **I have seen this**.
3. Send one in airplane mode, close the app, open it again, then turn airplane mode off. It should arrive.
4. Check that **Call 112** opens the dialler with 112 filled in, then go back without calling.
