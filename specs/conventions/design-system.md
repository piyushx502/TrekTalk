# Design conventions

Everything here is in `:core:design`. The look is called **Handset**, after a well-made field radio: a calm part to read, and below it a deck with keys, within reach of a thumb. It is built on Material 3. The reasons are in [the spec](../features/0009-handset-look.md).

- **The deck** is what is touched. It is lichen-coloured and at the bottom. The tabs float above its lower edge. What is above the deck is only read.
- **A key has a hard lower edge and goes down.** What has no edge cannot be pressed, except a row with an arrow and an underlined text. A key that is switched off lies flat.
- **Shapes have a meaning.** A point goes ahead, a square ends something, and Talk is a rounded square in the middle of the tabs. Only the SOS button is a pill, with a warning sign beside its word. On the map, the mark of an SOS is a circle, like the dots that mark the own place and a chosen place on the map.
- **One ruler.** What is measured stands on it: a talk, the time since somebody was seen, a climb, a download. It never shows invented data.
- Flat. No shadows, gradients or glow. One dark main key on a screen.
- Lists are rows, not cards, except in the new look below. Not every row needs an icon, a line and an arrow.

## Colours

| Colour | Light | Dark | Used for |
|---|---|---|---|
| Ground | `#EDEEE9` | `#20252A` | What is read |
| Deck | `#CBCA86` | `#43442F` | What is touched |
| Main key | `#29323A` | `#DEDDB0` | The one main action |
| Pale key | `#F8F8F0` | `#5C5D44` | Every other key |
| Indigo | `#2B3A8C` | `#B7C0FA` | The own route, the own voice, recording, connected |
| Amber | `#7A4300` | `#FFB95C` | Ordinary problems, always with a triangle and words |
| SOS red | `#B3261E` | `#B3261E` | Everything about an SOS |

- All colours are in `Color.kt`, those of the deck in `DeckColors`. A colour is written down once. `ContrastTest` checks them: texts have a contrast of at least 4.5, borders and signs at least 3.
- The app follows the phone's light or dark mode, unless the user chose **Always light** or **Always dark** in Profile. `MainActivity` decides this and gives it to `TrekTalkTheme`, so a screen never asks the phone itself. Colours are not taken from the wallpaper, so the app looks the same on every phone.
- **SOS red is only for SOS.** Material's own error colour is the same red, so the app replaces it with amber-brown. Talk is never red.
- On SOS red, text is pure white. In dark mode the SOS button has a cream outline, because red alone is hard to see on the dark deck. While it is held it fills from the left with `SosHeld`. Keys on red have the edge `SosEdge`.
- Colour is never the only sign. A text or shape says the same.

## The tabs and Talk

The tabs are a dark green pill with Talk in the middle. The reasons are in [the spec](../features/0010-floating-navbar.md). It is the first part of a new look, so its colours differ from the deck.

- Its colours are in `BarColors`. The bar is slightly see-through, so `ContrastTest` checks it on the lightest and the darkest ground.
- `TalkTabs` in `:app` is the bar. `TabPlaces` and `TabGlide` hold the places and the movement as plain numbers, `BarSpace` turns them for the side of a tablet and for languages read from right to left, and `BarLook` draws.
- The content goes on behind the bar. **Every screen must keep its last row and its keys above it:** `Deck` does so by itself, everything else uses `Modifier.aboveTabs()` or `tabRoom()`. Draw screens inside `InApp` in picture tests, so that the bar is in the picture.
- What is touched is at its new place at once. Only the drawing moves.

- All modules share their texts in the finished app. Give a text a name that no other module uses, such as `profile_treks`. `TextNamesTest` finds two different texts with the same name.

## The new look: History, Squad, Profile and the offline maps

These screens have the look of the tabs. The reasons are in the specs of [the list](../features/0011-history-screen.md), of [the trek page](../features/0012-trek-page.md) and of [Profile](../features/0013-profile-screen.md). The deck rules above do not apply to them. Trek check and Privacy have it as well. The Squad tab has it since [spec 0015](../features/0015-squad-list.md), and so do the sheets of the Trek tab. The Trek tab itself still has the Handset look.

**For every page**

- Its colours are in `PageColors` (`LocalPageColors`): cream or very dark green pages, cards without a line or a shadow, and dark green or mint for routes and the main button.
- The most important card stands at the top and is dark green: `head`, with `onHead` and `quietOnHead` for what is on it.
- `PillButton` is the main button, and with `isQuiet` the other choice beside it. `PillSign` is a sign on a map, and the arrow back beside a title. A press changes the colour of both a little. There is no ripple.
- `CardPage` is a page of cards: the title (`PageTitle`) stands still, and each `card` folds below it and above the tabs. `plain` is for words between the cards, which do not fold.
- A card folds at a line, and `Fold` holds this as plain numbers. What is almost closed cannot be tapped.
- Something to choose, to fill in or to answer opens in a `PageSheet`. It rises from below over the page and the tabs in 0.46 seconds, slowly and evenly, and never past its end. Its `close` lets it sink first and then does what was chosen.
- With a `sosButton`, the SOS button stays bright above the dimmed page, exactly where it is on the page (`SosOnPage`), and never in the sheet. The sheet ends below it, or stands beside it in a low, wide window. Where the page has none at the top, as on the Trek tab, it is at the top end.
- A problem is a `ProblemLine`: amber, with a triangle and words.
- Corners are larger than in the Handset look: 32 dp at the top of a sheet, 28 dp for a card, 20 dp for a field and a `PillSign`. Buttons and bars are round at their ends.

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
- Corners are small: 6 to 12 dp, except in the new look. They are in `Shape.kt`, with the shapes of the main keys (`KeyShape`).
- Every screen must work with text at 200%, on its side, and on a tablet.
- What can be scrolled shows it: a bar at the side, and a line where the text is cut (`scrollsVisibly`). A text that ends cleanly above a key would look complete.

## Movement and vibration

- Movement answers a touch or explains a change, and takes less than half a second. Only a climb is drawn a little longer, once, a card of History grows into its page in 0.85 seconds, the map of a trek then follows its route for about 4 seconds, which a tap ends, and the container of the open tab takes up to 0.75 seconds, or 1.2 seconds past Talk. Colour and opacity never overshoot. Nothing moves all the time, except a bar while the app is busy.
- A key goes down in 60 ms and comes up a little softer (`keyTravel`). Its touch area never moves.
- The map (except on the page of a trek in History), running numbers and everything about an SOS do not move or fade, apart from the keys.
- With the phone's animations off, everything still works. A time that is a rule, such as the 3 or 5 seconds of the SOS button, uses `RealTime`, so that the phone's animation speed cannot change it.
- `Context.vibrate` is only for holding SOS and for the start and end of a talk. It also works in Battery Saver. Everything else uses the phone's touch feedback, and only when something is confirmed, refused or switched.

## Shared parts

| Part | What it shows |
|---|---|
| `TrekTalkTheme` | Colours, text styles, shapes and movement. Wraps the whole app |
| `Deck`, `MapAndPanel` | The ground of what is touched. A map with a readout above and the deck below, or beside it in a wide window. The SOS button has a raised corner |
| `LocalTabRoom`, `aboveTabs`, `tabRoom` | How much room the floating tabs need |
| `Key`, `MainButton`, `SecondButton`, `MapButton` | Everything that is pressed |
| `QuietButton`, `IconAction` | The third choice, and a sign that can be touched |
| `RulerBar`, `drawRuler` | The ruler, and a bar that fills up on it |
| `ClimbChart` | The climb of a trek. A finger can choose a place on it |
| `SectionTitle`, `Rule`, `InfoRow` | Titles, lines and rows |
| `StateLine`, `Notice` | A state in a few words, and something the user should know. Screen readers hear changes |
| Short messages (`AppFrame`) | Why something did not work, at the top for a few seconds. Green and round like the tabs. Touches go through |
| `EmptyState`, `LoadingState`, `BusyBar` | Nothing here yet, loading, and working on something |
| `PersonDisc`, `BatteryLevel` | A person's first letter, and how full a battery is |
| `mapPicture` | A small still map |
| `PillButton`, `PillSign` | What is pressed in the new look. A button can be quiet |
| `CardPage`, `card`, `plain`, `PageTitle` | A page of folding cards in the new look, and its title |
| `Fold`, `Cutout`, `foldAt` | How a card folds at a line |
| `PageSheet`, `SheetContent` | A sheet that rises from below. Pictures of sheets show its content alone |
| `PageRow`, `CardSign` | A line of a card that leads on, and a sign inside a card that can be touched |
| `SosOnPage`, `SosBelowSheets` | Where the SOS button of a page is. A sheet shows its own at the same place. If the button is too low for that, the one of the page is out of sight while the sheet is open |
| `PageField` | A field with its name above it, and a hint or a problem below |
| `ContactSheet`, `ContactQuestion` | Changes the emergency contact, or asks for it before a trek, and says what this person gets |
| `PillBar` | How far something is, such as a download. The number stands in words beside it |
| `ProblemLine` | A problem in the new look |
| `TrackMap` | The map with a route, this phone's position and the other members |
| `RouteMap` | The map of a finished trek, with its signs and its steepness |
| `FramedMap` | The map with a frame, to choose an area |
| `TrekFigures` | Distance, time, average pace and elevation gain |
| `formatDistance`, `formatDuration`, `formatPace`, `formatElevation`, `formatAway`, `agoText` | Numbers and times in the phone's own style |

A part belongs here if two features use it. They get plain values, such as `MapPoint` and `HeightPoint`, and know nothing about squads or treks.

When the tabs move to the side, and when the deck stands beside the map, is decided only in `WindowRules.kt`.

`Pictures` in `core/design/src/sharedTest` draws screens without a phone. Every module uses it, and the pictures are in its `build/pictures` after the tests. Look at them after every change.

## On the map

The map is light in dark mode too, so its colours never change. The route and the own place are indigo.

| Marker | Meaning |
|---|---|
| Dark, full square | Heard from within the last 2 minutes |
| Dark frame, white name plate | 2 to 10 minutes ago |
| Grey frame, white name plate | More than 10 minutes ago |
| SOS red, round and larger, with an exclamation mark | This person sent an SOS |

A marker always has a name. It never disappears without a reason, because the last known place matters.

## Words on the screen

- Short and plain. Say what happened, then what to do: "Location is off. Turn it on to continue recording."
- A key says what it does: **Finish trek**, not "OK".
- Never promise more than is known. **Sent** is not "received".
- Ask before anything that cannot be undone: finish, leave, remove, delete, end an SOS.
- Every icon without a visible label has a description for screen readers.

## Used outdoors

- The most important key is wide and at the bottom, within reach of a thumb.
- On the SOS screens, **Call 112** keeps its place while the other buttons change. A second tap must not hit it by mistake, and a tap meant for it must not hit another button.
- On the SOS screens, who needs help and the buttons stay in sight, and only the facts scroll. If the window is too low for that, Call 112 stays in sight.
- The app has no compass. A direction to a person is shown from north, and says so. It is left out if the two are too close to tell. The age of both positions stands beside it.
- A message never covers the SOS button.
- The SOS button must be held for 3 seconds, or for 5 seconds without a trek, whatever the phone's animation speed is. The button fills up to show how far it is. Without a trek, a card counts the seconds and never takes the touch from the button.
- The own SOS screen is cream like the rest of the new look. The alarm for somebody else's SOS is red over everything.
- **Are you safe?** and **Send an SOS?** are sheets as well. The answer that changes nothing stands last, where the finger still is, and the sheet takes **I am safe** only after 0.7 seconds, so a double tap cannot end an SOS. It ends after the sheet has sunk. An SOS is sent at once, without waiting for the sheet.
- **Finish this trek?** follows the same rules: Keep recording stands last, and the sheet takes **Finish trek** only after 0.7 seconds. It goes away if the trek ends or an SOS begins.
- Vibration marks the start and end of a talk and of holding SOS, because the screen is hard to read in the sun.
