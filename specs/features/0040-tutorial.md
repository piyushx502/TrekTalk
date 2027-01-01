# Spec: The tutorial at the first start

**Status:** approved by the owner on 2027-01-01. Wish 2 of [spec 0024](0024-the-28-wishes.md). The drawings, titles, texts, the style (one climb) and the place in **Settings** are approved.

## What this feature is for

Somebody who opens TrekTalk for the first time sees a map and does not know what the app can do. Five short pages show it in under a minute. The most important one is how to get help.

## What the user sees

All five pages are **one long climb**, in the style of the trek drawings. A trail begins in the valley. Each swipe carries the user further up, and each topic is a stop on the trail.

The day moves from **morning to the next sunrise**: morning in the valley (stop 1), bright day (stop 2), sunset (stop 3), night with moon and stars (stop 4), and the next sunrise at the top (stop 5). Dusk and dawn pass gently between the stops. Dark mode makes the same journey with darker evening and night skies and a softer sunrise at the top.

Layers stand at different depths in front of the sky (far mountains, nearer mountains, woods, trail, phones, hiker, foreground and passing trees). As the user swipes, the camera pulls back slightly and turns along the climb, each stretch with its own gentle move. While resting on a page, small details stay quietly alive (drifting clouds, birds, twinkling stars, falling water, waving flag and friends, breathing hiker, looking marmot, and a subtle sway). Tilting the phone turns the view gently, starting from however the phone is held and slowly following if the user shifts their hold.

On each stop, a **solid phone** sits in the scene and shows the three steps by itself, with a moving hand showing where to tap or hold. As each step plays, its number lights up and its words get heavier; finished steps turn into a tick. One run takes about **7.5 seconds**. When it finishes, a small replay arrow appears beside the phone so the user can watch the three steps again with a tap.

| Stop | Title | Three steps | Line below |
|---|---|---|---|
| 1, valley | **Record your trek** | 1. Tap **Start trek**<br>2. Put the phone away<br>3. At the end, tap **Finish trek** | Your way is saved, also with the screen off. |
| 2 | **Go together** | 1. Open **Squad**<br>2. Tap **Create a squad**<br>3. Let the others scan your code | On a trek together, you see each other on the map. |
| 3 | **Hold to talk** | 1. Hold the microphone<br>2. Speak, up to 15 seconds<br>3. Let go, and it is sent | On a trek with your squad, while there is signal. |
| 4 | **Get help** | 1. Hold the red **SOS** button up there<br>2. Keep holding until it is full<br>3. See who has seen it | It can text your emergency contact. It does not replace 112. |
| 5, top | **Maps without signal** | 1. Open **Profile**, then **Settings**<br>2. Tap **Offline maps**, **Add an area**<br>3. Frame your trek and download it | Do this at home, on Wi-Fi. |

The landscape answers what happens on the phone:

- **Stop 1:** the yellow route on the trail begins once **Start trek** is tapped.
- **Stop 2:** the two friends walk in to meet once they have scanned the code.
- **Stop 3:** the friend jumps and sound rings spread out while talking and answering.
- **Stop 4:** rings spread out from the call for help, and the two friends come with lamps.
- **Stop 5:** the route draws itself on the paper map as it downloads, and the flag goes up on the summit when it is ready.
- **Stop 5:** when the flag goes up, the friends jump and colored paper flies.
- **On the way:** the people walk with their knees, lean into the hill and blink. A campfire burns at stop 1. Fireflies and now and then a shooting star show at stop 4.
- **Smoothness:** each layer is painted flat once and then tilted as a finished picture. Goal: 60 pictures per second on the Xiaomi.

On every page:

- **Skip** is at the top left, and the real **SOS** button at the top right, where it is on the Trek tab.
- A small climb line shows how far one is. Below it is the button **Next**. On the last page it says **Let's go**, and **Skip** stays.
- One can swipe in both directions, or tap **Next**. The way back on the phone leads to the page before.

**The ending:** after **Let's go**, the phone in the scene grows to fill the screen and opens into the real **Trek** tab. **Skip** leads there at once. As today, that tab explains the location and asks for it.

**Again later:** **Profile**, **Settings** has a new line **How TrekTalk works**. It opens the same pages. **Skip**, **Let's go** and the way back from the first page then lead back to Settings.

## The rules

1. The tutorial comes by itself only for new people. Whoever already has a trek, a squad, a name or an emergency contact on the phone does not see it after the update.
2. It counts as seen after **Skip** or **Let's go**. If the app is closed before that, it begins again from the first page at the next start.
3. **SOS is the real button.** Holding it takes **3 seconds** during a trek or without a squad, and **5 seconds** when you have squads and none is chosen for a trek. The tutorial has no practice SOS button; on the fourth page a yellow arrow points up to the real button, and the drawn phone only shows the fill bar and what happens once an SOS is sent. During an SOS its page covers the tutorial. Afterwards the tutorial is at the same page as before.
4. **An invite comes first.** Whoever opens the app through an invite answers it first. The tutorial follows.
5. **A tapped notification, the widget and the SOS of the held icon always open at once.** The tutorial then waits for the next ordinary start.
6. The SOS of somebody else covers the tutorial, as it covers every page.
7. It asks for no permission, sends nothing, saves only that it was seen, and works without signal. Reading how the phone is tilted needs no permission and stops when the screen is not visible.
8. The tabs are hidden while it is open. A recording goes on, and talks of the squad are still heard.
9. The mountain moves with the finger and comes to rest slowly, like the rest of the app. If the phone's animations are off, everything stays a still picture: pages change at once, the phone does not play through the steps, and there is no camera sway or tilting.
10. The drawing is made of shapes, not of large picture files, so the app hardly grows. No red button in the drawing mimics the real SOS button, and none of the drawing lies behind the real SOS button.

## When things go wrong

| What happens | What the app does |
|---|---|
| The phone is turned sideways | The picture sits on the left and the words on a panel on the right. The same page stays open |
| The phone has no motion sensor | The scene stays level and does not tilt |
| A finger holds SOS while another taps **Next** or **Skip** | Nothing changes until SOS is let go |
| Animations are off | A still picture is shown; pages change at once with no sway, step playback or tilt |
| Very large text or a low screen | On very large text only sky and hills remain and the text can be scrolled. On a small phone the drawn phone gets smaller. **Skip**, **SOS** and **Next** always stay in sight |
| A screen reader is on | It reads the page number, the title and the text, and skips the drawing |
| The app is deleted and installed again | The phone knows nothing any more, so the tutorial comes again |

## How we will test it

**Automatic checks, on the PC:** tests for who sees it and when (new, after the update, with an invite, with a notification, closed halfway), that the picture matches the approved drawings and that tilting works upright and sideways, that **Skip** and SOS are on every page, that **Profile > Settings > How TrekTalk works** opens the tutorial, and that it asks for nothing. Pictures of the pages: light, dark, large text, sideways and on a small phone. All earlier tests.

**The owner, on both phones (about 5 minutes):**

1. After the update, open TrekTalk. The tutorial must **not** appear, and your treks are still there.
2. Open **Profile**, **Settings**, **How TrekTalk works**. Watch the three steps play on the phone, then tap the replay arrow. Tilt the phone gently and swipe to the top and back.
3. Tap **Skip** on a page in the middle. You are back in Settings.
4. Look at the pages in dark mode and with the phone on its side.

The first start itself is tried on a virtual phone, because on your phones the app would have to be deleted with all its treks.

## Not in this feature

- Trying things out with fake buttons, films or sound.
- An SOS to a closed phone. Page 4 therefore does not promise that an SOS always arrives.
