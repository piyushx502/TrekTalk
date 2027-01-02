# Code map: where to change what

Look here first, instead of reading all the code. Find the place, then open only those files. [How the app is built](current.md) explains how the parts work together.

**Keep it true:** whoever adds, renames, moves or deletes a file changes its line here in the same commit. **Before you build a new part of a screen**, look under [Shared parts](#shared-parts-coredesign). If a second feature needs a part, move it there instead of copying it.

## I want to change ...

| What | Start here |
|---|---|
| Colours, text sizes, spacing, movement | `core/design` → `theme/` |
| Buttons, sheets, cards, empty pages, rows | `core/design` → `components/` |
| The tab bar and the Talk button | `app` → `view/components/TalkTabs.kt`, `BarLook.kt`, `TabGlide.kt` |
| How one page changes to another | `app` → `view/navigation/PageTransitions.kt`, `HomeNavGraph.kt` |
| The Trek tab | `trek` → `view/screens/TrekScreen.kt`, `view/components/TrekPanel.kt`, `TrekRecording.kt` |
| Trek check, Privacy | `trek` → `view/screens/` |
| Who comes along, joining a trek | `trek` → `CompanyFlow.kt`, `CompanySheets.kt`, `JoinSheets.kt`; rules in `shared` → `data/squad/SquadTreks.kt`, `domain/squad/SquadTrek.kt` |
| Recording of positions | `app` → `tracking/TrackingService.kt`; `shared` → `data/trek/TrekRecorder.kt` |
| Distance, climb, pace | `shared` → `domain/trek/TrackStats.kt`, `TrekWay.kt` |
| The list of squads | `squad` → `view/screens/SquadScreen.kt`, `SquadList.kt`, `SquadCard.kt` |
| A chat | `squad` → `view/screens/ChatScreen.kt`, `ChatMessages.kt`, `Bubble.kt`, `ChatFoot.kt`; `shared` → `data/chat/ChatCenter.kt`, `presentation/chat/ChatViewModel.kt` |
| Photos in a chat | `squad` → `view/components/photos/`; `shared` → `data/chat/PhotoLoader.kt`, `PhotoSaver.kt`, `data/squad/StoredPhotos.kt` |
| Voice messages | `squad` → `ChatRecording.kt`; `shared` → `data/chat/RealChatVoice.kt` |
| Live talk | `squad` → `TalkKey.kt`, `VoiceLine.kt`; `shared` → `data/voice/Voice.kt`; `app` → `voice/` |
| Invites, joining and leaving a squad | `squad` → `AddSheets.kt`, `InviteContent.kt`, `DetailsSheet.kt`; `shared` → `data/squad/SquadRepository.kt` |
| The SOS button and pages | `sos` → `view/`; `shared` → `data/sos/SosCenter.kt` |
| The text to the emergency contact | `shared` → `data/sos/EmergencyTexts.kt`; `app` → `sos/PhoneTextSender.kt` |
| History and the page of a trek | `history` → `view/screens/` |
| Maps without signal | `maps` → `view/screens/`; `app` → `map/PhoneOfflineMaps.kt` |
| Profile, Statistics, Settings, About | `profile` → `view/screens/` |
| The tutorial at the first start | `app` → `tutorial/` |
| Notifications | `app` → `push/`; `shared` → `data/push/`; `supabase/functions/` |
| The home-screen widget | `app` → `widget/TrekWidgets.kt` |
| The connection to the server | `shared` → `data/squad/SquadSession.kt`, `network/SupabaseTransport.kt`; `supabase/` |
| What is saved on the phone | `shared` → `storage/` |
| Encryption and the message format | `shared` → `domain/crypto/`, `domain/message/` |
| Words on the screen | `src/main/res/values/strings.xml` of the module |

Tests of a module stand under its `src/test`. Those of `shared` stand under `shared/src/androidHostTest` and `shared/src/commonTest`.

## Shared parts: `core/design`

In `core/design/src/main/kotlin/com/trektalk/design/`.

**`components/`: buttons, rows and texts**

| File | What it is |
|---|---|
| `Pills.kt` | `PillButton` (main and quiet), `PillSign`, `pressedGently` |
| `Buttons.kt` | `Key`: the large key that can be pressed in |
| `PageParts.kt` | `ProblemLine`, `PageRow`, `PillBar`, `PageField`, `CardSign` |
| `Texts.kt`, `Words.kt` | `Chevron`, `EmptyState`, `EmptyWords`, `NameAndFigure`, `LoadingState`; `QuietText` and `MainText`, the usual kinds of text |
| `Format.kt` | Distance, height, duration, pace, megabytes, dates and "ago" as text |
| `SquadTile.kt` | `FaceTile`, `LetterTile` (a person, round), `SquadTile` (a squad, square): picture or first letter; `rememberPicture`, `readPicture` |
| `TrekTogether.kt` | `TrekBar`, `WalkerList`, `Faces`: who is on a trek |
| `ContactPicker.kt` | Button that opens the phone's contacts |
| `ContactSheet.kt` | Asks for the number of the emergency contact |
| `BusyBar.kt` | Thin progress bar that keeps its room |

**`components/`: pages and sheets**

| File | What it is |
|---|---|
| `CardPage.kt` | `CardPage`, `PageTitle`: a page of cards that fold at its edges |
| `PageSheet.kt` | `PageSheet`, `SheetContent`, `SheetHead`, `SheetText`, `DeleteSheet`: every sheet that asks something |
| `SosSheet.kt` | Sheet that keeps the SOS button above it |
| `SosInSheets.kt` | Keeps a sheet open while SOS is held; short messages in sheets |
| `SosPlace.kt` | Where the SOS button sits on a page |
| `TabRoom.kt` | Room kept free for the tabs and the SOS bar |
| `WindowRules.kt`, `Touches.kt` | When a window is wide or low, and text large; what is on its way out takes no touch |
| `ScrollBar.kt` | Shows that something can be scrolled |
| `ScreenPreviews.kt` | Previews: light, dark, large text, sideways |

**`components/`: movement**

| File | What it is |
|---|---|
| `Flowing.kt` | `flowIn`, `flowOut`, `FlowRoom`, `FlowSwap`, `FlowMark`, `growsFrom` |
| `Growing.kt` | A card that grows into its page and back |
| `GrowingPage.kt` | A page that grows out of the tapped point |
| `Fold.kt` | How cards fold at the edges of a list |

**`components/`: maps and drawings**

| File | What it is |
|---|---|
| `MapSurface.kt` | The map view itself. All other maps use it |
| `TrackMap.kt` | Map with the own position, the track and the others |
| `RouteMap.kt` | Map of a finished route |
| `RouteTypes.kt`, `RouteMotion.kt`, `RouteSigns.kt` | Data, movement and signs of `RouteMap` |
| `PlaceMap.kt` | Map of one place, and a drawing of it without signal |
| `FramedMap.kt` | Map with a fixed frame, to choose an area |
| `MapAndSheet.kt` | Map with a sheet that can be dragged |
| `MapMarkers.kt`, `MapFaces.kt` | People on the map |
| `MapPicture.kt` | A still picture of a map |
| `MapTypes.kt` | Points, markers and the map style |
| `MapDrawing.kt` | What the maps draw in the same way |
| `MapCredit.kt` | Credit of the map makers |
| `SteadyPlace.kt` | Keeps the own dot still while the phone is still |
| `ClimbPlaces.kt` | Tap or slide along a climb |
| `OverMap.kt` | Pages that glide over the map of the Trek tab, and where its sheet is |
| `Ridges.kt` | `TrekMountain`, `EmptyRidges`, `RidgedHead`: the mountain drawings |
| `SmallPictures.kt` | Makes a picture very small, for sending |
| `Phone.kt` | Vibration, permissions, opening the settings |

**`theme/`**

| File | What it is |
|---|---|
| `Color.kt`, `HeadColors.kt`, `RidgeColors.kt` | All colours; the green head; the mountain drawings |
| `Type.kt`, `Size.kt`, `Shape.kt` | Text styles; spacing and touch sizes; corners |
| `Flow.kt`, `FlowVectors.kt`, `Motion.kt` | The one kind of movement, and whether animations are on |
| `Theme.kt` | Puts everything together |

## Trek: `trek`

In `trek/src/main/kotlin/com/trektalk/trek/view/`.

| File | What it is |
|---|---|
| `screens/TrekScreen.kt` | The Trek tab |
| `screens/TrekCheckScreen.kt` | Trek check |
| `screens/PrivacyScreen.kt` | Privacy |
| `navigation/TrekNavigation.kt` | Ways to these pages |
| `components/TrekActions.kt`, `TrekOpen.kt` | What the Trek tab can do; what is open over it |
| `components/TrekPanel.kt` | The sheet: before, recording, interrupted, saved |
| `components/TrekRecording.kt` | Figures while recording, and **Finish** |
| `components/ClimbStrip.kt` | The climb while recording |
| `components/SavedTrek.kt` | After a trek: mountain, distance, time, climb |
| `components/TrekQuestions.kt` | Finish the trek? Change the mode? Location is off |
| `components/ModeChoice.kt` | Endurance or Performance |
| `components/CompanyFlow.kt`, `CompanySheets.kt` | Who comes along |
| `components/JoinSheets.kt` | Join a trek of the squad, and who is on it |
| `components/ChosenGround.kt` | The ground that glides to what is chosen |
| `components/Check.kt`, `PushCheck.kt`, `TrekCheckButton.kt` | The points of Trek check, and its card |
| `components/GpsLine.kt` | How exact GPS is before the start |
| `components/PermissionExplanation.kt`, `LocationRefused.kt` | Asking for location, and after a no |
| `components/SinkingGround.kt` | The page after the question for location |
| `components/MarkerCard.kt`, `PersonSlot.kt` | Card of a person on the map |
| `components/FriendTrails.kt` | The trails of friends for the map, and their colours |
| `components/LargeFigure.kt` | A large number inside a sentence |
| `components/Leaving.kt` | What is on its way out takes no touch |

## SOS: `sos`

In `sos/src/main/kotlin/com/trektalk/sos/view/`. Change it with special care.

| File | What it is |
|---|---|
| `screens/OwnSosScreen.kt` | The page during the own SOS |
| `screens/AlertScreen.kt` | The SOS of somebody else |
| `screens/SosPreviews.kt` | Previews only |
| `components/SosButton.kt`, `SosHold.kt`, `HoldCard.kt` | The button, how long to hold, the countdown |
| `components/SosOverlay.kt` | Shows an SOS over every tab |
| `components/SosBars.kt` | Red bars at the top of the tabs |
| `components/SosQuestions.kt` | Send an SOS? Am I safe? |
| `components/FullScreen.kt`, `PageKeys.kt`, `RedParts.kt` | Layout, keys and parts of the SOS pages |
| `components/EmergencyContact.kt`, `TextLine.kt`, `TextQuestion.kt` | The contact, the state of the text, permission for texts |
| `components/NorthDial.kt` | Direction to somebody |
| `util/Direction.kt`, `Reach.kt`, `SosPhone.kt`, `SosWindow.kt` | Direction in words; how far the SOS got; calls and texts; status bar |

## Squad: `squad`

In `squad/src/main/kotlin/com/trektalk/squad/view/`.

| File | What it is |
|---|---|
| `screens/SquadScreen.kt`, `SquadActions.kt`, `SquadPreviews.kt` | The Squad tab, what it can do, its previews |
| `screens/ChatScreen.kt`, `ChatRoute.kt` | One chat, and what connects it to its data |
| `screens/ChatOpen.kt`, `OpenSheets.kt`, `ChatEffects.kt` | What is open over a chat and what its buttons do; its sheets; what happens by itself, such as keeping the screen on |
| `navigation/SquadNavigation.kt` | Ways to the list and a chat |

**`components/`: used by all of them**

| File | What it is |
|---|---|
| `SquadHead.kt` | Head of the list and of a chat |
| `SheetParts.kt`, `SquadNews.kt`, `SquadText.kt` | Cards, answers and letter pictures in sheets; short messages in sheets; roles and times as text |
| `SquadOverlay.kt`, `OverlaySheets.kt` | Invites and notices on any tab |
| `PushQuestion.kt` | Asks for notifications |
| `SosLine.kt`, `Moves.kt` | An SOS in the chat; small movements, and the ring that slides |

**`components/list/`: the list of squads**

| File | What it is |
|---|---|
| `SquadList.kt`, `SquadCard.kt` | The list, and one row |
| `SearchParts.kt` | Search and what it finds |
| `RowMenu.kt` | Which row is held, and its menu to pin and mute |
| `NoSquad.kt`, `FirstSquad.kt` | The empty page, and how it becomes the list |
| `AddSheets.kt`, `CreateContent.kt` | The sheet behind the plus button: create or join a squad |

**`components/details/`: one squad and its people**

| File | What it is |
|---|---|
| `DetailsSheet.kt`, `DetailsParts.kt`, `PeopleCard.kt` | Details of a squad and its people |
| `InviteContent.kt`, `MountainCode.kt` | The invite and its code |
| `LookContent.kt`, `LookParts.kt`, `OwnName.kt` | Name, colour and picture; the own name |

**`components/chat/`: a chat**

| File | What it is |
|---|---|
| `ChatMessages.kt`, `Bubble.kt` | The messages, and one of them |
| `ChatFoot.kt`, `ChatWriting.kt` | The field to write in |
| `ChatSheets.kt`, `HoldMenu.kt`, `SwipeReply.kt` | Read by, reactions, menu of a message, swipe to reply |
| `ChatParts.kt`, `ChatText.kt` | Keys, faces and the sound wave; words |
| `ChatPages.kt`, `OverChat.kt`, `ChatGrowth.kt` | Pages over a chat, and how a chat grows out of its row |
| `TrekParts.kt` | The trek of the squad |

**`components/photos/`: photos and places**

| File | What it is |
|---|---|
| `ChatDrafts.kt`, `PhotoSources.kt`, `PhotoDraft.kt`, `SendPhotosPage.kt`, `SendablePhoto.kt` | Choosing, holding, looking through and shrinking photos |
| `PhotoBubble.kt`, `PhotoPage.kt`, `PhotoPictures.kt`, `PhotoModels.kt`, `SmallPicture.kt` | Photos in the chat, on the whole screen, in memory, as data; the picture of a squad |
| `SavePhotosSheets.kt` | Save photos before they are deleted |
| `MyPlaceSheet.kt`, `PlacePage.kt` | Send a place, and look at one |

**`components/talk/`: voice**

| File | What it is |
|---|---|
| `ChatRecording.kt` | Recording a voice message |
| `TalkKey.kt`, `VoiceLine.kt`, `MicrophonePermission.kt` | Hold to talk, who is talking, permission |

## History: `history`

In `history/src/main/kotlin/com/trektalk/history/view/`.

| File | What it is |
|---|---|
| `screens/HistoryScreen.kt` | The list of treks |
| `screens/TrekDetailsScreen.kt` | The page of a trek |
| `navigation/HistoryNavigation.kt` | Ways to these pages |
| `components/TrekCard.kt`, `TrekMonth.kt`, `PeriodFilter.kt` | One trek in the list, months, choosing a time |
| `components/Fold.kt`, `Folding.kt` | How the list folds |
| `components/TrekPage.kt`, `SheetState.kt`, `Opening.kt` | Map and sheet of a trek, its stops, how it opens |
| `components/TrekHead.kt`, `TrekTiles.kt`, `TrekDetailsList.kt`, `TrekMenu.kt` | Title, figures, content, export and delete |
| `components/ClimbView.kt`, `PlaceGlide.kt` | The climb, and the place that glides on it |
| `components/KilometerRow.kt`, `KilometerMark.kt` | The kilometres |
| `components/TrekMarks.kt` | The marks of a trek on its map |
| `components/TrekText.kt`, `Movement.kt` | Dates and times as text; how long movements take |

## Offline maps: `maps`

In `maps/src/main/kotlin/com/trektalk/maps/view/`.

| File | What it is |
|---|---|
| `screens/OfflineMapsScreen.kt`, `NewAreaScreen.kt` | The areas, and a new one |
| `navigation/MapsNavigation.kt` | Ways to these pages |
| `components/AreaCard.kt`, `MapTile.kt` | One area, and its small picture |
| `components/MapWithPanel.kt` | Map with a panel below or beside it |
| `components/SizeCheckSheet.kt`, `DeleteAreaSheet.kt`, `OfflineMapMessages.kt` | Size, deleting, failed downloads |

## Profile: `profile`

In `profile/src/main/kotlin/com/trektalk/profile/view/`.

| File | What it is |
|---|---|
| `screens/ProfileScreen.kt`, `StatisticsScreen.kt`, `SettingsScreen.kt`, `AboutScreen.kt` | The four pages |
| `navigation/ProfileNavigation.kt` | Ways to them |
| `components/TrailTop.kt`, `PageTiles.kt`, `RowCards.kt` | The head with the picture; tiles; cards with rows |
| `components/PictureSheet.kt`, `PictureSources.kt`, `PictureCrop.kt` | Choosing and cutting the picture |
| `components/YearCard.kt`, `Bars.kt`, `RecordsCard.kt` | Years, bars and records |
| `components/MapsCard.kt` | Offline maps in Settings |
| `components/Sheets.kt`, `Choices.kt` | Name, mode, photos, light or dark |
| `components/ContactsSheet.kt` | Emergency contacts |
| `components/HeadRow.kt`, `Licences.kt` | About, and the licences |
| `components/CardParts.kt`, `ProfileText.kt` | Heads and figures of cards; numbers and dates as text |

## The app around it: `app`

In `app/src/main/java/com/trektalk/app/`.

| File | What it is |
|---|---|
| `MainActivity.kt`, `TrekTalkApplication.kt`, `di/AppModule.kt` | Start of the app |
| `view/navigation/MainNavGraph.kt`, `HomeNavGraph.kt`, `BottomNavOptions.kt`, `OpenTapped.kt`, `PageTransitions.kt` | Frame, pages of the tabs, the four tabs, tapped notifications, page changes |
| `view/components/AppFrame.kt`, `MapPage.kt`, `StatusIcons.kt` | Frame of every page, pages with a map, the clock above |
| `view/components/TalkTabs.kt`, `BarLook.kt`, `BarSpace.kt`, `TabGlide.kt`, `TabPlaces.kt`, `TabSlide.kt` | The tab bar, and sliding between tabs |
| `tracking/TrackingService.kt`, `TrackingServiceControl.kt`, `LocationPoint.kt` | Recording with the screen off |
| `map/PhoneOfflineMaps.kt`, `StableTiles.kt` | Downloads of map areas |
| `push/SignalService.kt`, `GooglePushPhone.kt`, `RenewJob.kt` | Signals from Google, and the address of this phone |
| `push/PhoneNoticeBoard.kt`, `NoticeWords.kt`, `Tap.kt`, `PendingTap.kt`, `TrekAnswerReceiver.kt` | Notifications, their words and what a tap does |
| `push/AlarmService.kt`, `PhoneSiren.kt`, `PhotoAlarmReceiver.kt` | SOS alarm while closed; warning before photos are deleted |
| `sos/SosRinger.kt`, `PhoneTextSender.kt`, `TextResultReceiver.kt` | Siren, and texts over the SIM card |
| `voice/Sound.kt`, `OpusCodec.kt`, `PhoneLoudness.kt` | Microphone, loudspeaker, packing of sound, the wave |
| `phone/AndroidPhoneStatus.kt`, `AndroidPhoneNetwork.kt`, `VisibleActivities.kt` | Battery, Wi-Fi, whether the app is on screen |
| `phone/PhonePhotoAlbums.kt`, `PhonePlaceFinder.kt`, `PhoneMotion.kt`, `PhoneSteadyPlace.kt` | Gallery, own place, whether the phone is still |
| `widget/TrekWidgets.kt` | The widget |
| `tutorial/Moment.kt`, `MomentValues.kt`, `TutorialCamera.kt`, `Drawing.kt`, `FlatLayer.kt`, and the drawings in `res/raw/tutorial.xml` | The tutorial's drawn layers, camera and movement |
| `tutorial/TutorialScene.kt`, `TutorialScreen.kt`, `TutorialWords.kt`, `TutorialMotion.kt`, `PhoneTilt.kt`, `TutorialStart.kt` | The tutorial's picture with its phones, pages, tilting and when it starts |

## Everything without a screen: `shared`

In `shared/src/commonMain/kotlin/com/trektalk/shared/`. What only Android can do stands in `shared/src/androidMain`.

**`presentation/`: the state of each screen.** `trek/TrekViewModel.kt`, `squad/SquadViewModel.kt`, `chat/ChatListViewModel.kt`, `chat/ChatViewModel.kt`, `chat/ChatLines.kt` (days and the mark for new messages), `chat/PlaceViewModel.kt`, `chat/SavePhotosViewModel.kt`, `voice/VoiceViewModel.kt`, `sos/SosViewModel.kt`, `history/HistoryViewModel.kt`, `history/TrekDetailsViewModel.kt`, `maps/OfflineMapsViewModel.kt`, `profile/ProfileViewModel.kt`, `push/PushViewModel.kt`, and `ViewModelFlows.kt` (what they share).

**`data/`: the work**

| File | What it is |
|---|---|
| `squad/SquadRepository.kt` | All squads of this phone: create, join, leave, keep connected |
| `squad/SquadSession.kt` | The connection of one squad |
| `squad/CatchUp.kt`, `Patience.kt`, `Urgency.kt`, `ConnectionRule.kt` | Missed messages; pauses between tries; SOS goes first; when to be connected |
| `squad/Transport.kt` | What the server can do |
| `squad/SquadStore.kt`, `TrekSquad.kt` | Squads between app starts; who a trek is shared with |
| `squad/SquadListener.kt` | What the features that use a squad must offer |
| `squad/SquadMap.kt`, `Whereabouts.kt` | Sends the own position, keeps those of others |
| `squad/SquadTreks.kt` | One trek for the whole squad |
| `squad/SquadTrails.kt` | The way of everybody on it |
| `squad/LookKeeper.kt`, `PortraitKeeper.kt`, `OwnPicture.kt`, `StoredPhotos.kt` | Look of a squad, pictures of people, the own one, photos on the server |
| `chat/Chats.kt`, `ChatCenter.kt`, `ChatReader.kt`, `OpenChat.kt` | What chats can do, the work behind it, reading, which chat is open |
| `chat/Drafts.kt`, `ReadNotes.kt` | Unsent messages; "read by" |
| `chat/ChatVoice.kt`, `RealChatVoice.kt` | Voice messages |
| `chat/PhotoLoader.kt`, `PhotoSaver.kt`, `PhotoPhone.kt` | Loading and saving photos; what the phone must offer |
| `sos/SosCenter.kt` | Everything about an SOS |
| `sos/EmergencyTexts.kt`, `TextRecord.kt` | Texts to the emergency contact, and how far they got |
| `trek/TrekRecorder.kt`, `TrekRepository.kt` | Saves the points; the saved treks |
| `voice/Voice.kt`, `Sound.kt`, `SoundTurns.kt` | Live talk; microphone and loudspeaker; who may use them |
| `push/Push.kt`, `PushAddress.kt`, `PushSignals.kt`, `SosAlarm.kt` | Waking a closed app, and its alarm |
| `push/Notice.kt`, `Notices.kt`, `PhotoTimes.kt`, `PhotoWarnings.kt` | Which notifications there are and when |
| `maps/OfflineMaps.kt`, `phone/Phone.kt`, `phone/TextSender.kt` | What the phone must offer |
| `settings/AppSettings.kt` | Settings of the user |

**`domain/`: the rules**

| File | What it is |
|---|---|
| `Time.kt` | The time |
| `trek/Trek.kt`, `TrackStats.kt`, `TrekWay.kt`, `ClimbPoint.kt`, `Mountain.kt` | A trek; distance and climb; steepness and kilometres; its climb; its mountain |
| `trek/TrekSummary.kt`, `TrekTotals.kt`, `TrekCalendar.kt`, `TrekPeriod.kt` | A trek in a list; sums and records; years; choosing a time |
| `trek/GpsSignal.kt`, `Stillness.kt`, `Gpx.kt` | How exact GPS is; whether the phone is still; export |
| `squad/Squad.kt`, `Member.kt`, `Position.kt`, `Marker.kt`, `Portrait.kt`, `SquadLook.kt`, `SquadSummary.kt`, `SquadTrek.kt` | Squads, people, places, looks and treks together |
| `chat/Chat.kt`, `ChatText.kt`, `Photos.kt`, `Jpeg.kt` | Messages, typed text, photos |
| `sos/Sos.kt`, `Contacts.kt`, `EmergencyText.kt` | An SOS, emergency contacts, the texts to them |
| `voice/Talks.kt`, `MissedTalk.kt`, `Wave.kt` | Talks, missed talks, the wave |
| `maps/Area.kt`, `AreaSize.kt`, `Place.kt` | Areas of the map and their size |
| `message/Content.kt`, `ContentCodec.kt`, `MessageLayout.kt`, `MessageSender.kt`, `MessageReceiver.kt` | The message format. Its numbers must never change |
| `crypto/Invite.kt`, `InviteLock.kt`, `MessageCrypto.kt`, `Primitives.kt` | Encryption |

**`storage/`: the database on the phone.** `TrekDatabase.kt` (a new version needs a migration and a test), `TrekDao.kt`, `Treks.kt`, `TrekNotes.kt`, `ChatDao.kt`, `ChatTables.kt`, `Messages.kt`, `VoiceMessages.kt`, `SquadCards.kt`, `Members.kt`, `Portraits.kt`, `Positions.kt`, `SosTables.kt`, `Transaction.kt`, `LocalSettings.kt`, `FullStorage.kt` (`couldSave`: for work behind the screens, so that full storage does not close the app).

**`network/`: the server.** `SupabaseTransport.kt`, `SupabaseErrors.kt`, `AppError.kt`.

**`di/`: puts the parts together.** `SharedModule.kt`, `SharedConfig.kt`.

**Only on Android:** `di/AndroidSharedModule.kt`, `domain/crypto/Primitives.android.kt`, `storage/KeystoreSecretBox.kt`, `storage/SharedPreferencesSettings.kt`, `storage/Transaction.android.kt`.
