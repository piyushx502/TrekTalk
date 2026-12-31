# Design conventions

Everything here is in `:core:design`. It is built on Material 3. All pages have the same look, except the red ones of an SOS: cream or very dark green pages, cards, and dark green or mint for what matters.

- **SOS comes first.** It is red, and nothing else is. It always has a warning sign beside its word, and nothing ever lies over it.
- **The main button** is a dark green pill, and there is one on a page. The other choice beside it is a pale pill.
- **Shapes have a meaning.** A filled square ends something, and Talk is a rounded square in the middle of the tabs. **A circle is a person**, on the map and everywhere else, and a square with round corners is a squad. The mark of an SOS on the map is a red circle.
- What is measured never shows invented data. Without data there is a pale line or a dash.
- Flat. No shadows, gradients or glow.

An older look, called [Handset](../features/0009-handset-look.md), had an olive deck with keys. Little is left of it, see [below](#what-is-left-of-the-older-look).

## Colours

| Colour | Light | Dark | Used for |
|---|---|---|---|
| Ground | `#F5EFDD` | `#16271F` | Pages and sheets |
| Card | `#FFFEFA` | `#21382D` | Cards and signs on a map |
| Mint tile | `#CFEAD6` | `#2D4F3F` | What is chosen, and the other choice beside the main button |
| Main button | `#18382A` | `#8CC4A0` | The one main action |
| Amber | `#7A4300` | `#FFB95C` | Ordinary problems, always with a triangle and words |
| SOS red | `#B3261E` | `#B3261E` | Everything about an SOS |

- All colours are in `Color.kt`, those of the pages in `PageColors`. A colour is written down once. `ContrastTest` checks them: texts have a contrast of at least 4.5, borders and signs at least 3.
- The app follows the phone's light or dark mode, unless the user chose **Always light** or **Always dark** in Profile. `MainActivity` decides this and gives it to `TrekTalkTheme`, so a screen never asks the phone itself. Colours are not taken from the wallpaper, so the app looks the same on every phone.
- **SOS red is only for SOS.** Material's own error colour is the same red, so the app replaces it with amber-brown. Talk is never red.
- On SOS red, text is pure white. In dark mode the SOS button has a cream outline, because red alone is hard to see on dark green. While it is held it fills from the left with `SosHeld`. Keys on red have the edge `SosEdge`.
- Colour is never the only sign. A text or shape says the same.

## The tabs and Talk

The tabs are a dark green pill with Talk in the middle. The reasons are in [the spec](../features/0010-floating-navbar.md).

- Its colours are in `BarColors`. The bar is slightly see-through, so `ContrastTest` checks it on the lightest and the darkest ground.
- `TalkTabs` in `:app` is the bar. `TabPlaces` and `TabGlide` hold the places and the movement as plain numbers, `BarSpace` turns them for the side of a tablet and for languages read from right to left, and `BarLook` draws.
- The content goes on behind the bar. **Every screen must keep its last row and its buttons above it:** `MapAndSheet` does so by itself, everything else uses `Modifier.aboveTabs()` or `tabRoom()`. Draw screens inside `InApp` in picture tests, so that the bar is in the picture.
- What is touched is at its new place at once. Only the drawing moves.

- All modules share their texts in the finished app. Give a text a name that no other module uses, such as `profile_treks`. `TextNamesTest` finds two different texts with the same name.

## The pages

They have the look of the tabs. The reasons are in the specs of [the list of treks](../features/0011-history-screen.md), of [the page of a trek](../features/0012-trek-page.md), of [Profile](../features/0013-profile-screen.md), of [the Squad tab](../features/0015-squad-list.md) and of [the Trek tab](../features/0021-trek-screen.md).

**For every page**

- Its colours are in `PageColors` (`LocalPageColors`): cream or very dark green pages, cards without a line or a shadow, and dark green or mint for routes and the main button.
- The most important card stands at the top and is dark green: `head`, with `onHead` and `quietOnHead` for what is on it.
- `PillButton` is the main button, and with `isQuiet` the other choice beside it. `PillSign` is a sign on a map, and the arrow back beside a title. A press changes the colour of both a little. There is no ripple.
- `CardPage` is a page of cards: the title (`PageTitle`) stands still, and each `card` folds below it and above the tabs. `plain` is for words between the cards, which do not fold.
- A card folds at a line, and `Fold` holds this as plain numbers. What is almost closed cannot be tapped.
- Something to choose, to fill in or to answer opens in a `PageSheet`. It rises from below over the page and the tabs in 0.46 seconds, slowly and evenly, and never past its end. Its `close` lets it sink first and then does what was chosen.
- With a `sosButton`, the SOS button stays bright above the dimmed page, exactly where it is on the page (`SosOnPage`), and never in the sheet. The sheet ends below it, or stands beside it in a low, wide window. Over a page without one, it is at the top end.
- A problem is a `ProblemLine`: amber, with a triangle and words.
- Corners: 32 dp at the top of a sheet, 28 dp for a card, 20 dp for a field and a `PillSign`. Buttons and bars are round at their ends.

**Drawings**

- Empty pages and the end of a trek show mountain ridges, see [the spec](../features/0035-more-graphics.md). They are shapes in `Ridges.kt`: `EmptyRidges` for an empty page, `RidgedHead` for the green card at the top of a page, and `TrekMountain` for a trek. Their colours are in `RidgeColors.kt`.
- No drawing is near an SOS button, none shows weather, and none is red. Screen readers skip them, so the words beside them say everything.
- `TrekMountain` shows only measured heights. With large text or on a low screen a drawing gets smaller or is left out (`hasRoomForRidges`).

**The Trek tab**

- `MapAndSheet` is a map with a sheet over its lower end, or beside it in a wide window. The sheet cannot be dragged. What is too long in it scrolls, but its main button always stays in sight. The map keeps its size and is only told how much of it is covered.
- **SOS is at the top right of the map**, as on the Squad tab, and at the top left where people read from right to left. It is at the same place before, during and after a trek, on the page that asks for the location, and while a sheet is open. Only a red bar at the top, a turn of the phone or another text size moves it, and it is then at its new place at once.
- The name of the squad, or the card of a person, stands at the other side and ends before SOS. **Show my location** is a sign just above the sheet.
- When a trek starts or ends, the sheet glides to its new height in 0.46 seconds, like a `PageSheet`, and **Show my location** goes with it. SOS never moves. While a finger holds SOS, nothing moves.
- **A message takes the place of a line that is already there**, so the sheet keeps its height during a recording. The reason why a trek cannot be finished stands inside the pale button, and the climb has its place before there is anything to show.
- What fades out can no longer be pressed, with a finger or a screen reader.
- With very large text or on a low screen the climb is left out, so that the map keeps its room.

**History and the page of a trek**

- In the list, cards fold below the month instead of the title. `monthPlace` holds where the month stands.
- A page grows out of its card (`TrekPage`, `OpenCard`). This map is drawn as part of the page (`canMove`), so it can move. All other maps cannot.
- `RouteMap` is the map of a finished trek. `RouteLook` says what it shows at a moment: how much of the route is drawn, a mark, one kilometre, and what lies over the map. The map moves there by itself, unless a finger has moved it. `RouteSigns` draws the start, the end, the highest place and the mark. `MapSurface` is the empty map below both `RouteMap` and `TrackMap`.
- The sheet of a trek has three stops (`SheetState`, `SheetStop`). Its date and distance always stay in sight. In a wide window it stands beside the map and does not move.
- The details in the sheet fold like the cards (`Folding`, `FoldingBox`). Words get smaller and fade, but are never squeezed. The first tap on something folded only brings it out.
- Steepness has three colours, on the page in `PageColors.steepness` and `steepGround`, on the map in `MapColors.Steepness`. On a dark page steep is the lightest, because dark green could not be seen. The map stays light, so there steep is always the darkest.
- The numbers of a trek page are worked out in `TrekWay` in `:shared`: the climb, the slopes, the kilometres and the highest place.
- `mapPicture` draws a small still map without credits. The source must be named one tap away, as the **i** on the large map does.

## Text, sizes and shapes

- **Anek Latin** for everything, in one file that holds every width and weight. Numbers are narrow and large with a small unit (`smallUnit`), words are normal. It may be shipped with the app; its licence is in `core/design/src/main/assets/licenses`, together with that of the icons (Material Symbols).
- Nothing is smaller than 14 sp. Every digit has the same width, so a running number does not jump.
- Distances (`Space`), heights of keys (`TouchSize`) and largest widths (`MaxWidth`) are in `Size.kt`. Nothing that can be touched is smaller than 48 dp.
- Material's own corners are small, 6 to 12 dp, and are in `Shape.kt`. The keys on red use them. Pages have the larger ones [above](#the-pages).
- Every screen must work with text at 200%, on its side, and on a tablet.
- What can be scrolled shows it: a bar at the side, and a line where the text is cut (`scrollsVisibly`). A text that ends cleanly above a button would look complete.

## Movement and vibration

- Movement answers a touch or explains a change, and takes less than half a second. Only a climb is drawn a little longer, once, a card of History grows into its page in 0.85 seconds, the map of a trek then follows its route for about 4 seconds, which a tap ends, and the container of the open tab takes up to 0.75 seconds, or 1.2 seconds past Talk, and longer by the time the phone was held up, because it never jumps. Colour and opacity never overshoot. Nothing moves all the time, except a bar while the app is busy.
- A pressed button only changes its colour a little. Its touch area never moves. The keys on red also go down in 60 ms and come up a little softer (`keyTravel`).
- Running numbers and everything about an SOS do not move or fade, apart from the keys on red. The map is never drawn in a new size step by step.
- With the phone's animations off, everything still works. A time that is a rule, such as the 3 or 5 seconds of the SOS button, uses `RealTime`, so that the phone's animation speed cannot change it.
- `Context.vibrate` is only for holding SOS and for the start and end of a talk. It also works in Battery Saver. Everything else uses the phone's touch feedback, and only when something is confirmed, refused or switched.

## Shared parts

Use these before building a new part. What a second feature needs moves here instead of being copied. The [code map](../architecture/code-map.md) says which file each part is in.

| Part | What it shows |
|---|---|
| `TrekTalkTheme` | Colours, text styles, shapes and movement. Wraps the whole app |
| `MapAndSheet`, `SheetColumn` | A map with a sheet over its lower end, or beside it in a wide window, and SOS at the top right of the map. `SheetColumn` puts the parts of the sheet below each other |
| `LocalTabRoom`, `aboveTabs`, `tabRoom` | How much room the floating tabs need |
| `Key` | What is pressed on the red pages of an SOS |
| Short messages (`AppFrame`) | Why something did not work, at the top for a few seconds. Green and round like the tabs. Touches go through |
| `EmptyState`, `LoadingState`, `BusyBar` | Nothing here yet, loading, and working on something |
| `mapPicture` | A small still map |
| `PillButton`, `PillSign`, `pressedGently` | What is pressed. A button can be quiet. `pressedGently` is for a button of another shape |
| `CardPage`, `card`, `plain`, `PageTitle` | A page of folding cards, and its title |
| `Fold`, `Cutout`, `foldAt` | How a card folds at a line |
| `PageSheet`, `SheetContent` | A sheet that rises from below. Pictures of sheets show its content alone |
| `PageRow`, `CardSign` | A line of a card that leads on, and a sign inside a card that can be touched |
| `SosOnPage`, `placeSos` | Where the SOS button of a page is. A sheet shows its own at the same place. Every page with SOS at the top of a map asks `placeSos`, so that it is at one place |
| `PageField` | A field with its name above it, and a hint or a problem below |
| `ContactSheet`, `ContactQuestion` | Changes the emergency contact, or asks for it before a trek, and says what this person gets |
| `PillBar` | How far something is, such as a download. The number stands in words beside it |
| `ProblemLine` | A problem: amber, with a triangle and words |
| `TrackMap` | The map with a route, this phone's position and the other members. It can be told how much of its lower end is `covered`, and puts what it shows in the middle of the rest |
| `RouteMap` | The map of a finished trek, with its signs and its steepness |
| `FramedMap` | The map with a frame, to choose an area |
| `formatDistance`, `formatDuration`, `formatPace`, `formatElevation`, `formatAway`, `agoText` | Numbers and times in the phone's own style |

A part belongs here if two features use it. They get plain values, such as `MapPoint` and `HeightPoint`, and know nothing about squads or treks.

When the tabs move to the side, and when a sheet stands beside the map, is decided only in `WindowRules.kt`.

`Pictures` in `core/design/src/sharedTest` draws screens without a phone. Every module uses it, and the pictures are in its `build/pictures` after the tests. Look at them after every change.

## What is left of the older look

- `Key`, with `KeyColors`, is what is pressed on the red pages of an SOS (`RedParts` in `:sos`). It has a hard lower edge and goes down when it is pressed.
- `LocalDeckColors` has the old olive colours. `Key` takes the colours of a key that is switched off from it. `EmptyState` takes its ground from it, and its shape from `KeyShape`.

Use neither for anything new. They go away once the SOS pages and `EmptyState` no longer need them.

## On the map

The map is light in dark mode too, so its colours never change. The route and the own place are dark green with a white edge, on the Trek tab as in History. The small **i** that names the source of the map always stays in sight, because the map's terms ask for that. The own place is in the middle of the part that no sheet covers.

| Marker | Meaning |
|---|---|
| Picture with a dark frame, or white letter on dark; an arrow if the direction is known | Heard from within the last 2 minutes |
| Paler picture, or dark letter on white; white name plate, no arrow | 2 to 10 minutes ago |
| Grey picture or letter, grey frame, white name plate, no arrow | More than 10 minutes ago |
| SOS red, with an exclamation mark and without a picture. It is smaller than a person and lies above everybody | This person sent an SOS |

A marker always has a name. It never disappears without a reason, because the last known place matters.

## Words on the screen

- Short and plain. Say what happened, then what to do: "Location is off. Turn it on to continue recording."
- A button says what it does: **Finish trek**, not "OK".
- Never promise more than is known. **Sent** is not "received".
- Ask before anything that cannot be undone: finish, leave, remove, delete, end an SOS.
- Every icon without a visible label has a description for screen readers.

## Used outdoors

- The most important button is wide and at the bottom, within reach of a thumb. SOS is at the top right on the tabs that have it, and always at the same place.
- On the SOS screens, **Call 112** keeps its place while the other buttons change. A second tap must not hit it by mistake, and a tap meant for it must not hit another button.
- On the SOS screens, who needs help and the buttons stay in sight, and only the facts scroll. If the window is too low for that, Call 112 stays in sight.
- The app has no compass. A direction to a person is shown from north, and says so. It is left out if the two are too close to tell. The age of both positions stands beside it.
- A message never covers the SOS button.
- The SOS button must be held for 3 seconds, or for 5 seconds without a trek, whatever the phone's animation speed is. The button fills up to show how far it is. Without a trek, a card counts the seconds and never takes the touch from the button.
- The own SOS screen is cream like the other pages. The alarm for somebody else's SOS is red over everything.
- **Are you safe?** and **Send an SOS?** are sheets as well. The answer that changes nothing stands last, where the finger still is, and the sheet takes **I am safe** only after 0.7 seconds, so a double tap cannot end an SOS. It ends after the sheet has sunk. An SOS is sent at once, without waiting for the sheet.
- **Finish this trek?** follows the same rules: Keep recording stands last, and the sheet takes **Finish trek** only after 0.7 seconds. It goes away if the trek ends or an SOS begins.
- Vibration marks the start and end of a talk and of holding SOS, because the screen is hard to read in the sun.
