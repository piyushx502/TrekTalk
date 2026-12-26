# Spec: The text to the emergency contact sends itself

**Status:** approved by the owner on 2026-12-24 with all three recommendations. Built on the branch `automatic-emergency-text`; not yet tested on real phones.

**Changes when built:** rule 15 and choice 3 of [spec 0014](0014-several-squads-and-safe-sos.md), where you press send yourself, and the line about SMS in step 6 of the plan.

## What this feature is for

Today an SOS opens your message app with a finished text, and you must still press send. Somebody who is hurt may not manage that. From now on the app sends the text itself.

## What the user sees

**Once, in calm times.** When you save an emergency contact, the app explains: **During an SOS, TrekTalk texts this person your position by itself. Your phone company may charge for it.** Then Android asks for permission to send SMS. Whoever has a contact already is asked at the next start of a trek. The question never comes during an SOS.

**During an SOS.** After the hold, the text goes out. The SOS page shows one line about it, in place of the button:

- **Texting your emergency contact…**
- **Text sent to your emergency contact at 14:32**
- **Text not sent, still trying**, with the button **Text my emergency contact**, which opens the message app as today

**After "I am safe"** the same person gets: **I am safe now. The SOS is over.**

## The rules

1. The text goes only to the saved emergency contact, and only because of an SOS that you started by holding the button. Nothing else in the app can send a text.
2. It goes out in every SOS, with a squad, without a trek, and with **Only me**. The SOS to the squads is not delayed by it.
3. It has the same words as today: that you need help, your position with a map link, and how old the position is.
4. At most three texts for one SOS: the first at once; a second only if the first had no position and one is found; and the one after **I am safe**, only if an earlier one was sent.
5. **Sent** means that the phone company took it. It does not mean that it was read, and the app never says so.
6. Without a mobile signal the phone keeps trying until it is sent or the SOS ends, also after the app was closed and opened again. A text never goes out twice.
7. The number and the text stay on the phone. They are never in a log and never reach our server.
8. **Call 112** stays the largest button whenever the SOS did not get through.

## When things go wrong

| What happens | What the app does |
|---|---|
| You refuse the permission | Everything works as today: the button opens the message app. Profile says **You must press send yourself**, with a way to allow it |
| No contact is saved | No text. The button opens the message app without a number, as today |
| The storage is full | The text goes out anyway, once, and the SOS page is there. If Android closes the app before there is room, the SOS is lost |
| No signal, flight mode, no SIM, no credit | **Text not sent, still trying**, with the button |
| The phone company refuses it for good | **Text not sent**, with the button |
| Two SIM cards | The one that Android uses for texts. If none is chosen, the button is offered |
| The number is wrong | The app cannot know this. The page shows the number, as today |
| SOS by mistake | Tap **I am safe**. The text cannot be called back, but the second one says that it is over |
| The phone's own system asks again, as some makers do | The app shows the button at once, so nothing depends on it |

## Settled while building

- **How often it tries:** after 15, 30, 60 and then every 90 seconds, as long as the SOS lasts. Android asks the user if an app texts more than 30 times in half an hour, and this stays below. It goes on with the screen off, because an SOS records a trek. If Android ends the app, it goes on when the app is opened again.
- **Refused:** after five refusals that are not about the signal, the page says **Text not sent**. Android does not tell "no credit" apart from other refusals.
- **Not known:** if the app or the phone goes off just while a text is handed over, nobody can know whether it went out. The app never sends it again by itself. It says **TrekTalk does not know if your text was sent** and shows the button.
- **After "I am safe" without signal** the app tries the last text for 12 hours, or until a new SOS starts. If the first text is not known to have been sent, this one is not sent either.
- **The contact is changed during an SOS:** a text that has not gone out yet goes to the new number. If the old person was texted already, that person gets "I am safe", and for the new one there is the button.
- **An old position** counts as a position, with its age in the text. So no second text follows.
- **Where a number is typed,** the sheet itself explains the text, and Android asks right after it.

## How we will test it

**Claude, on the PC:** with a stand-in for the phone company: sent, refused, no signal for hours, app closed at any moment, never twice, at most three, never to another number, nothing in the log. The question about the permission never appears during an SOS. Pictures of all states.

**The owner, on both phones. Set your other phone as the emergency contact first, and never call 112:**

1. Start a trek with **Only me** and hold SOS. The text should arrive without another tap.
2. Tap **I am safe**. The second text should arrive.
3. Repeat it in flight mode. After you turn flight mode off, one text should arrive, not two.
4. Refuse the permission and repeat step 1. The message app should open after a tap on the button.

## What the owner should know

- **Google Play restricts this permission.** It has an exception for emergency texts, but we must explain the use in a form, and Google can refuse. Until then it works on phones where the app is installed directly. If Google refuses, the version in the store goes back to pressing send.
- The privacy policy, its texts in the app and the notes for Google Play change with it.
- The phone's own SMS costs money, usually very little, more when abroad.

## Choices approved with this spec

The recommendation counts in each of them.

1. **When does it send?** Recommended: at once when the SOS starts, because holding for 3 or 5 seconds is already the confirmation. The other way is a tap on **Text my emergency contact**, which then sends without opening the message app.
2. **In every SOS, or only with "Only me"?** Recommended: in every SOS, because a squad can be without signal too.
3. **A second text after "I am safe"?** Recommended: yes, or the person keeps worrying.
