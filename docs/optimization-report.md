# Optimization report

For the owner. Plain words. This file says what has been checked, what has been changed and what is still open.

## 1. Where we are

- You approved all 28 points on 2026-12-26. 27 are done. One is only half solved: in point 20 the tab bar no longer jumps, but the short standstill is still there, because its cause was not found.
- All automatic tests on this PC pass. More than 30 of the new tests fail with the old app, so they prove their repairs. For about ten points no such proof is possible.
- The crash in point 1 is proven on the virtual phone: with the same steps the old app closes the first time, and the new app stayed open for four treks and while the phone was turned.
- The last check of all changes found no faults in the code.
- Nothing has been tried on a real phone.
- Three more faults were found, all already in the old app:
  - History without signal filled the memory: every small map picture that failed left several MB behind. Eight visits took about 300 MB on the virtual phone, now about 30 MB. Android closes an app that takes too much, also during a trek. Repaired.
  - If the small picture of a map took more than 10 seconds to draw, the app could close (seen once). Repaired.
  - The app closed once inside the map software while tabs were changed quickly. The cause is not proven. The likely one is removed: the app made a new map for every small picture and threw it away while it could still be busy. Now it uses one again and again.

## 2. Stages, estimate and tokens used

Tokens are in millions. "Estimate" is what we planned. "Used" is what the helpers had used when it was last counted.

| Stage | Helpers | Estimate | Used |
|---|---|---|---|
| Reading | 10 Haiku | 1.0 | 1.93 |
| Checking the must-never-fail areas and the tab bar | 3 Opus (SOS, recording, tab bar) | 0.5 | 0.60 |
| Checking | 5 Sonnet | 1.5 | 1.40 |
| Sorting the findings | 1 Sonnet | - | 0.20 |
| Fixing, last check, reporting | Opus and others | about 2.1 | 1.75 |

## 3. The 28 points

"How we know it is fixed":

- **Test proves it**: an automatic test failed on the old app and passes now.
- **Test passes**: an automatic test passes now, but it could not be shown failing on the old app.
- **No test**: an automatic test cannot show this.

| # | What was wrong, or what got better | State | How we know it is fixed |
|---|---|---|---|
| 1 | Going back from a finished trek crashed the app. During a recording it also cut the recording and the squad. | written | The crash was seen on the virtual phone. The new test has not been run yet |
| 2 | If the phone clock was fast and then corrected, the sign-in was not renewed. An SOS could not be sent for hours. | fixed | Test proves it |
| 3 | With full storage, the app closed at the moment of an SOS. Now it keeps trying, the SOS page with "I am safe" is there, and the text to your emergency contact goes out anyway. If Android closes the app before there is room, the SOS is lost. | fixed, with that limit | Test proves it |
| 4 | One failed question to the server cut a working squad connection. | fixed | Test proves it |
| 5 | The squad picture was loaded before an SOS could leave. | fixed | Test proves it |
| 6 | After Android restarted the app unseen, it waited 5 seconds for nothing. | fixed | Test passes |
| 7 | "I am safe" tapped on weak signal, with no trek, could stay on the phone. Android can still stop the app before it is sent. | improved | Test passes |
| 8 | Taken back into a squad during an SOS, "Tell my squad" did nothing. The same after leaving a squad yourself and coming back. | fixed | Test proves it |
| 9 | Turning the phone while holding SOS stopped the hold. The screen now does not turn while you hold. | fixed | Test proves it |
| 10 | "Allow" (location) on the own SOS page did nothing once Android stopped asking. It now opens the settings. | fixed | Test passes |
| 11 | In a rare case an alarm showed the name of an earlier person. | fixed | Test proves it |
| 12 | With full storage, the app closed during a trek. Points now wait in memory until there is room. They are lost if Android closes the app first. | fixed, with that limit | Test proves it |
| 13 | "Finish trek" right after "Continue" put new points into the finished trek. | fixed | Test proves it |
| 14 | A recording could stop without the promised notification. | fixed | Test proves it |
| 15 | Turning the phone stopped a voice message being recorded. | fixed | Test passes |
| 16 | A tapped notification was forgotten if the phone turned while the app started. | fixed | Test passes |
| 17 | The sheet on a trek page jumped to its end if a finger caught it. | fixed | Test proves it |
| 18 | In squad details, the own battery could be hours old. | fixed | Test passes |
| 19 | A photo taken out before sending was seen for a moment in the wrong place. | written | No test |
| 20 | Tab bar: no jump any more after a standstill. The standstill itself (up to 0.6 seconds) is still there. | **half solved** | Test proves the jump is gone |
| 21 | Every sign of life of a member rebuilt all notifications. | fixed | Test proves it |
| 22 | Every look at the server saved unchanged members and squads again. | fixed | Test proves it |
| 23 | The clock and the own position behind the map ran twice. | fixed | Test passes |
| 24 | The connection of the trek's squad is now read on its own. | done | Test passes |
| 25 | During a trek each GPS point was sorted three times. A finished trek was read again for nothing. | fixed | Test proves it for the second part. No test for the first |
| 26 | The route of a finished trek and the Profile totals are worked out in the background. | done | Test passes for Profile. No test for the route |
| 27 | Offline maps read the position every 3 seconds and redrew for every small step of a download. | fixed | Test proves it for the position. Test passes for downloads |
| 28 | Chat did extra work: heard talks, "Read by", saving a photo, zooming a photo. | fixed | Test proves it for all but zooming, which has no test |

Also done, as you approved:

- If the phone clock was fast at the start of a trek, the first GPS point counts as the start. Two limits were added that you have not seen yet: this happens only if the clock was wrong by 1 minute to 2 days, and if the clock is still wrong at the end, the end is moved too.
- A wrong first GPS point is left out of the line. This can change old treks a little. All points stay saved.
- The plan now says that the GPX file leaves out doubtful points.
- In a deleted squad, Reply and reactions are hidden in the menu that opens when you hold a message. Tapping an existing reaction still opens its list.

## 4. Tab times

Compared on the virtual phone, picture by picture, old and new app one after the other.

- The longest pause is the same in both: about 0.2 to 0.5 seconds, while the new page is built.
- The old app then jumps to the end: from Squad to History it draws only about 10 pictures. The new app draws about 40 and moves evenly, but on this slow virtual phone the movement ends up to a second later. A real phone should be held up less.
- No single cause was found for the pause that is left. Three recordings showed the time in different places each time.

## 5. All files of the app

This list is an appendix for reference.

State meanings:
- **done**: read and found fine.
- **changed**: repaired or made faster. The last column gives the point from section 3.
- **open**: something is still to be done.
- **left as it is**: something small was found, and we decided not to change it now.
- **read once**: read by one helper only.

### app

| File | State | Items |
|---|---|---|
| app/src/main/AndroidManifest.xml | done | - |
| app/src/main/java/com/trektalk/app/MainActivity.kt | changed | 16 |
| app/src/main/java/com/trektalk/app/TrekTalkApplication.kt | done | - |
| app/src/main/java/com/trektalk/app/di/AppModule.kt | changed | 15 |
| app/src/main/java/com/trektalk/app/map/PhoneOfflineMaps.kt | changed | 27 |
| app/src/main/java/com/trektalk/app/map/StableTiles.kt | done | - |
| app/src/main/java/com/trektalk/app/phone/AndroidPhoneNetwork.kt | done | - |
| app/src/main/java/com/trektalk/app/phone/AndroidPhoneStatus.kt | done | - |
| app/src/main/java/com/trektalk/app/phone/PhonePhotoAlbums.kt | done | - |
| app/src/main/java/com/trektalk/app/phone/PhonePlaceFinder.kt | done | - |
| app/src/main/java/com/trektalk/app/phone/VisibleActivities.kt | changed | 15 |
| app/src/main/java/com/trektalk/app/push/AlarmService.kt | done | - |
| app/src/main/java/com/trektalk/app/push/GooglePushPhone.kt | done | - |
| app/src/main/java/com/trektalk/app/push/NoticeWords.kt | done | - |
| app/src/main/java/com/trektalk/app/push/PhoneNoticeBoard.kt | changed | 11 |
| app/src/main/java/com/trektalk/app/push/PendingTap.kt | changed | 16 (new file) |
| app/src/main/java/com/trektalk/app/push/PhoneSiren.kt | done | - |
| app/src/main/java/com/trektalk/app/push/PhotoAlarmReceiver.kt | done | - |
| app/src/main/java/com/trektalk/app/push/RenewJob.kt | done | - |
| app/src/main/java/com/trektalk/app/push/SignalService.kt | done | - |
| app/src/main/java/com/trektalk/app/push/Tap.kt | done | - |
| app/src/main/java/com/trektalk/app/sos/PhoneTextSender.kt | done | - |
| app/src/main/java/com/trektalk/app/sos/SosRinger.kt | left as it is | - |
| app/src/main/java/com/trektalk/app/sos/TextResultReceiver.kt | left as it is | - |
| app/src/main/java/com/trektalk/app/tracking/LocationPoint.kt | done | - |
| app/src/main/java/com/trektalk/app/tracking/TrackingService.kt | changed | 13, 14 |
| app/src/main/java/com/trektalk/app/tracking/TrackingServiceControl.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/AppFrame.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/BarLook.kt | left as it is | - |
| app/src/main/java/com/trektalk/app/view/components/BarSpace.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/MapPage.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/StatusIcons.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/TabGlide.kt | left as it is | - |
| app/src/main/java/com/trektalk/app/view/components/TabPlaces.kt | done | - |
| app/src/main/java/com/trektalk/app/view/components/TalkTabs.kt | changed | 20 |
| app/src/main/java/com/trektalk/app/view/navigation/BottomNavOptions.kt | done | - |
| app/src/main/java/com/trektalk/app/view/navigation/HomeNavGraph.kt | done | - |
| app/src/main/java/com/trektalk/app/view/navigation/MainNavGraph.kt | left as it is | - |
| app/src/main/java/com/trektalk/app/view/navigation/OpenTapped.kt | done | - |
| app/src/main/java/com/trektalk/app/view/navigation/PageTransitions.kt | done | - |
| app/src/main/java/com/trektalk/app/voice/OpusCodec.kt | done | - |
| app/src/main/java/com/trektalk/app/voice/PhoneLoudness.kt | done | - |
| app/src/main/java/com/trektalk/app/voice/Sound.kt | done | - |

### build-logic

| File | State | Items |
|---|---|---|
| build-logic/src/main/kotlin/AndroidVersions.kt | read once | - |

### core

| File | State | Items |
|---|---|---|
| core/design/src/main/kotlin/com/trektalk/design/components/BusyBar.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Buttons.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/CardPage.kt | left as it is | - |
| core/design/src/main/kotlin/com/trektalk/design/components/ClimbPlaces.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/ContactSheet.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Fold.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Format.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/FramedMap.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Growing.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/MapAndSheet.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/MapMarkers.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/MapPicture.kt | changed | slow pictures |
| core/design/src/main/kotlin/com/trektalk/design/components/MapSurface.kt | open | 20 (standstill) |
| core/design/src/main/kotlin/com/trektalk/design/components/MapTypes.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/PageParts.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/PageSheet.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Phone.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Pills.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/PlaceMap.kt | left as it is | - |
| core/design/src/main/kotlin/com/trektalk/design/components/RouteMap.kt | changed | 1 |
| core/design/src/main/kotlin/com/trektalk/design/components/RouteMotion.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/RouteSigns.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/RouteTypes.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/ScreenPreviews.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/ScrollBar.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/SosInSheets.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/SosPlace.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/SosSheet.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/SquadTile.kt | left as it is | - |
| core/design/src/main/kotlin/com/trektalk/design/components/TabRoom.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/Texts.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/components/TrackMap.kt | left as it is | - |
| core/design/src/main/kotlin/com/trektalk/design/components/WindowRules.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Color.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/HeadColors.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Motion.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Shape.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Size.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Theme.kt | done | - |
| core/design/src/main/kotlin/com/trektalk/design/theme/Type.kt | done | - |

### history

| File | State | Items |
|---|---|---|
| history/src/main/kotlin/com/trektalk/history/view/components/ClimbView.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/Fold.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/Folding.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/Hills.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/KilometerRow.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/Movement.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/Opening.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/PlaceGlide.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/SheetState.kt | changed | 17 |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekCard.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekDetailsList.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekHead.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekMonth.kt | left as it is | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekPage.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekText.kt | left as it is | - |
| history/src/main/kotlin/com/trektalk/history/view/components/TrekTiles.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/navigation/HistoryNavigation.kt | done | - |
| history/src/main/kotlin/com/trektalk/history/view/screens/HistoryScreen.kt | left as it is | - |
| history/src/main/kotlin/com/trektalk/history/view/screens/TrekDetailsScreen.kt | changed | 26 |

### maps

| File | State | Items |
|---|---|---|
| maps/src/main/kotlin/com/trektalk/maps/view/components/AreaCard.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/AreaHills.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/DeleteAreaSheet.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/MapTile.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/MapWithPanel.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/OfflineMapMessages.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/components/SizeCheckSheet.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/navigation/MapsNavigation.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/screens/NewAreaScreen.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/screens/OfflineMapsScreen.kt | done | - |
| maps/src/main/kotlin/com/trektalk/maps/view/util/Megabytes.kt | left as it is | - |

### profile

| File | State | Items |
|---|---|---|
| profile/src/main/kotlin/com/trektalk/profile/view/components/Bars.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/CardParts.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/Choices.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/Licences.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/MapsCard.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/NameCard.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/ProfileText.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/RecordsCard.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/RowCards.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/Sheets.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/TotalTiles.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/components/YearCard.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/navigation/ProfileNavigation.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/screens/AboutScreen.kt | done | - |
| profile/src/main/kotlin/com/trektalk/profile/view/screens/ProfileScreen.kt | done | - |

### shared

| File | State | Items |
|---|---|---|
| shared/src/androidMain/kotlin/com/trektalk/shared/di/AndroidSharedModule.kt | done | - |
| shared/src/androidMain/kotlin/com/trektalk/shared/domain/crypto/Primitives.android.kt | done | - |
| shared/src/androidMain/kotlin/com/trektalk/shared/storage/KeystoreSecretBox.kt | done | - |
| shared/src/androidMain/kotlin/com/trektalk/shared/storage/SharedPreferencesSettings.kt | done | - |
| shared/src/androidMain/kotlin/com/trektalk/shared/storage/Transaction.android.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/ChatCenter.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/ChatReader.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/ChatVoice.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/Chats.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/Drafts.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/OpenChat.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/PhotoLoader.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/PhotoPhone.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/PhotoSaver.kt | changed | 28 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/ReadNotes.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/chat/RealChatVoice.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/maps/OfflineMaps.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/phone/Phone.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/phone/TextSender.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/Notice.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/Notices.kt | changed | 21 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/PhotoTimes.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/PhotoWarnings.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/Push.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/PushAddress.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/PushSignals.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/push/SosAlarm.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/settings/AppSettings.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/sos/EmergencyTexts.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/sos/SosCenter.kt | changed | 3, 8 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/sos/TextRecord.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/CatchUp.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/ConnectionRule.kt | changed | 6, 7 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/LookKeeper.kt | changed | 5, 22 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/Patience.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/SquadListener.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/SquadMap.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/SquadRepository.kt | changed | 24 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/SquadSession.kt | changed | 4, 22 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/SquadStore.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/StoredPhotos.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/Transport.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/TrekSquad.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/Urgency.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/squad/Whereabouts.kt | changed | 23 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/trek/TrekRecorder.kt | changed | 12, 13 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/trek/TrekRepository.kt | changed | 12, 25 |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/voice/Sound.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/voice/SoundTurns.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/data/voice/Voice.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/di/SharedConfig.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/di/SharedModule.kt | changed | 7, 12, 23 |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/Time.kt | read once | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/chat/Chat.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/chat/ChatText.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/chat/Jpeg.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/chat/Photos.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/crypto/Invite.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/crypto/InviteLock.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/crypto/MessageCrypto.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/crypto/Primitives.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/maps/Area.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/maps/AreaSize.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/maps/Place.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/message/Content.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/message/ContentCodec.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/message/MessageLayout.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/message/MessageReceiver.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/message/MessageSender.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/sos/EmergencyText.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/sos/Sos.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/Marker.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/Member.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/Position.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/Squad.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/SquadLook.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/squad/SquadSummary.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/ClimbPoint.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/Gpx.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/TrackStats.kt | changed | 25, choice on the wrong point |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/Trek.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/TrekCalendar.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/TrekSummary.kt | changed | 25 |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/TrekTotals.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/trek/TrekWay.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/voice/MissedTalk.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/voice/Talks.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/domain/voice/Wave.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/network/AppError.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/network/SupabaseErrors.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/network/SupabaseTransport.kt | changed | 2 |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/ViewModelFlows.kt | read once | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/chat/ChatLines.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/chat/ChatListViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/chat/ChatViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/chat/PlaceViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/chat/SavePhotosViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/history/HistoryViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/history/TrekDetailsViewModel.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/maps/OfflineMapsViewModel.kt | changed | 27 |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/profile/ProfileViewModel.kt | changed | 26 |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/push/PushViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/sos/SosViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/squad/SquadViewModel.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/trek/TrekViewModel.kt | changed | 24 |
| shared/src/commonMain/kotlin/com/trektalk/shared/presentation/voice/VoiceViewModel.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/ChatDao.kt | changed | 28 |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/ChatTables.kt | left as it is | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/LocalSettings.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/Members.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/Messages.kt | changed | 7 |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/Positions.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/SosTables.kt | changed | 8 |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/SquadCards.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/Transaction.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/TrekDao.kt | changed | 13, choice on the clock |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/TrekDatabase.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/Treks.kt | done | - |
| shared/src/commonMain/kotlin/com/trektalk/shared/storage/VoiceMessages.kt | left as it is | - |

### sos

| File | State | Items |
|---|---|---|
| sos/src/main/kotlin/com/trektalk/sos/view/components/EmergencyContact.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/FullScreen.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/HoldCard.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/NorthDial.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/PageKeys.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/RedParts.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/SosBars.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/SosButton.kt | changed | 9 |
| sos/src/main/kotlin/com/trektalk/sos/view/components/SosHold.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/SosOverlay.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/SosQuestions.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/TextLine.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/components/TextQuestion.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/screens/AlertScreen.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/screens/OwnSosScreen.kt | changed | 10 |
| sos/src/main/kotlin/com/trektalk/sos/view/screens/SosPreviews.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/util/Direction.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/util/Reach.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/util/SosPhone.kt | done | - |
| sos/src/main/kotlin/com/trektalk/sos/view/util/SosWindow.kt | done | - |

### squad

| File | State | Items |
|---|---|---|
| squad/src/main/kotlin/com/trektalk/squad/view/components/AddSheets.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/Bubble.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatDrafts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatFoot.kt | left as it is | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatGrowth.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatMessages.kt | changed | tidying |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatPages.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatParts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatRecording.kt | left as it is | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatSheets.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatText.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/ChatWriting.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/CreateContent.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/DetailsParts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/DetailsSheet.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/HoldMenu.kt | changed | deleted squad |
| squad/src/main/kotlin/com/trektalk/squad/view/components/InviteContent.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/LookContent.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/LookParts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/MicrophonePermission.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/MountainCode.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/MyPlaceSheet.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/NoSquad.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/OverChat.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/OverlaySheets.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/OwnName.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PeopleCard.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoBubble.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoDraft.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoModels.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoPage.kt | changed | 28 |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoPictures.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PhotoSources.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PlacePage.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/PushQuestion.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SavePhotosSheets.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SearchParts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SendPhotosPage.kt | changed | 19 |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SendablePhoto.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SheetParts.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SmallPicture.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadCard.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadHead.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadList.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadNews.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadOverlay.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/SquadText.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/TalkKey.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/components/VoiceLine.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/navigation/SquadNavigation.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/screens/ChatScreen.kt | changed | 18, 28, deleted squad |
| squad/src/main/kotlin/com/trektalk/squad/view/screens/SquadActions.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/screens/SquadPreviews.kt | done | - |
| squad/src/main/kotlin/com/trektalk/squad/view/screens/SquadScreen.kt | changed | 18 |

### supabase

| File | State | Items |
|---|---|---|
| supabase/chat.sql | done | - |
| supabase/clean-up.sql | done | - |
| supabase/functions/send-notifications/index.ts | done | - |
| supabase/indexes-and-checks.sql | done | - |
| supabase/join-approval.sql | done | - |
| supabase/leaving-and-new-members.sql | done | - |
| supabase/notifications.sql | left as it is | - |
| supabase/photos.sql | done | - |
| supabase/setup.sql | done | - |
| supabase/squad-looks.sql | done | - |
| supabase/storage-limits.sql | done | - |

### trek

| File | State | Items |
|---|---|---|
| trek/src/main/kotlin/com/trektalk/trek/view/components/Check.kt | left as it is | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/ClimbStrip.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/CompanyFlow.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/CompanySheets.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/LargeFigure.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/LocationRefused.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/MarkerCard.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/ModeChoice.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/PermissionExplanation.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/PushCheck.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/TrekCheckButton.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/TrekPanel.kt | left as it is | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/TrekQuestions.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/components/TrekRecording.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/navigation/TrekNavigation.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/screens/PrivacyScreen.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/screens/TrekCheckScreen.kt | done | - |
| trek/src/main/kotlin/com/trektalk/trek/view/screens/TrekScreen.kt | left as it is | - |
