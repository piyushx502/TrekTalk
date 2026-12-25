# Release and Google Play

For the owner. Google's rules were checked on 23 December 2026 and can change, so compare them with the linked pages when you fill in the forms.

## 1. Before anything else

- The tests in `docs/phone-tests.md` have passed.
- An independent expert has reviewed the encryption, the database rules and SOS.
- You have exported the treks you want to keep. The test version on your phones has a different signature, so Android cannot update it to the Play version. It must be uninstalled first, and **that deletes all its treks**.

## 2. Create the signing key

The key proves that an update comes from you. Never send the key or its passwords to anyone, and do not paste them into a chat with Claude.

1. In Android Studio, open **Build**, then **Generate Signed App Bundle or APK**. Choose **Android App Bundle** and **Next**.
2. Under **Key store path**, choose **Create new**.
3. Save the file **outside** the project folder, for example in `Documents\TrekTalk-key\trektalk.jks`.
4. Choose a long password and put it in a password manager. Set the validity to 25 years or more, and enter your name.
5. Choose the **release** variant and **Create**. The finished file is `app\release\app-release.aab`.
6. Copy the `.jks` file to a second safe place, such as a USB stick.

When you upload the first version, let Google manage the app signing key. Yours is then the upload key, which Google can replace if you lose it.

## 3. Google Play account

- A developer account costs 25 US dollars once, and Google checks your identity ([Google](https://support.google.com/googleplay/android-developer/answer/6112435)).
- A new personal account must first run a closed test with at least 12 testers for 14 days in a row ([Google](https://support.google.com/googleplay/android-developer/answer/14151465)).
- New apps must target Android 16, API level 36 ([Google](https://support.google.com/googleplay/android-developer/answer/11926878)). TrekTalk does.

## 4. Suggested answers for the forms

You are responsible for the answers, so read each one.

**Privacy policy:** the web address of your published `docs/privacy-policy.md`. The GitHub repository is private, so a link to it does not work.

**Ads:** no. **App access:** everything is available without special access. Explain that squad features need two phones.

**Data safety** ([Google](https://support.google.com/googleplay/android-developer/answer/10787469)):

| Question | Suggested answer |
|---|---|
| Does the app collect or share user data? | Yes, because of the random user number |
| Which data? | **User IDs**, for app functionality, required. **Device or other IDs**, for app functionality, optional, because notifications can be refused. This is the address of the phone for notifications |
| Is it shared? | Google and Supabase work for the app as service providers, so this should not count as sharing. Check it against Google's page |
| Is it encrypted on the way? | Yes |
| Can users ask for deletion? | Yes, through the contact address in the privacy policy |
| Photos, precise and approximate location, voice, messages, name | Google's page says that end-to-end encrypted data need not be listed if nobody in between can read it. This applies to what goes to the squad, also to photos and places in the chat. Our server sees only the size and the time of a photo. Listing it anyway is the more cautious choice |

If you list them: **Photos**, **Precise location** and **Approximate location**, each for app functionality and optional, because the user chooses each photo and each place. **Videos** and **Files**: no.

The map server sees which parts of the map are loaded. That can hint at a rough area. If you are unsure whether to list **Approximate location**, list it.

**Foreground service, type location** ([Google](https://support.google.com/googleplay/android-developer/answer/13392821)):

> The user taps "Start trek" to record a route, or starts an SOS. The service records the position while the screen is locked and shares it with the group the user has joined. A notification is visible the whole time. It stops when the user taps "Finish trek".

Google may ask for a short video of this.

**Foreground service, type short service:** the alarm of an SOS on a closed phone uses it for up to 3 minutes. When this was written, Google's page asked for an explanation only for other types. If the form asks for one:

> Another member of the user's group has started an SOS. The service plays the alarm for at most 3 minutes and ends when the user confirms it. A notification is visible the whole time.

**Location permission:** only while in use. The app does not ask for background location. For the chat, the app looks up the location only while the page for sending your place is open, or the page of a place that you sent or received. That second page shows the distance and direction, and nothing of it leaves the phone.

**Photos permission:** none. The app uses Android's own photo chooser, which hands over only the photos the user picks, and it can add photos to the gallery without a permission. So Google's form about access to photos and videos should not appear.

**Camera permission:** the app itself uses the camera only to scan an invite. A photo for the chat is taken by the phone's own camera app, but Android then also asks for this permission, because the app has it for the invites.

**Start when the phone starts** (`RECEIVE_BOOT_COMPLETED`): Android gives it without a question, and it needs no form. The app uses it to warn about photos that are deleted soon.

**SMS permission.** Google restricts `SEND_SMS`, and an app that is not the phone's message app needs an exception ([Google](https://support.google.com/googleplay/android-developer/answer/10208820), checked on 24 December 2026). The one that fits is listed as apps that send **SMS alerts in emergency situations**. It is temporary, Google reviews it, and **Google can refuse it**. When you upload the app, the Play Console shows a **Permissions Declaration Form**. Choose the emergency exception and explain:

> TrekTalk is a safety app for trekkers. When the user holds the SOS button for several seconds, the app texts the user's position to the one emergency contact that the user has saved. An injured person may be unable to open a message app and press send, and mobile data often fails where an SMS still gets through. The app sends at most three texts for each SOS: the call for help, the position if it was not known at first, and "I am safe". It never sends to any other number, never for advertising, and never without the user's SOS. It does not read messages. The user is told about it before Android asks, and can refuse.

Google may ask for a video: save a contact, answer the question, hold SOS, and show the text on a second phone. Say in the store description that the app does this, because it must be a main function of the app.

**If Google refuses,** ask Claude to make the store version without the permission. It is one line, `SEND_SMS`, in `app/src/main/AndroidManifest.xml`. Without it the app never asks, and during an SOS the user presses send in the message app, as before. The parts about sending by itself must then also leave the privacy policy and the privacy page of the app. An app that you install directly, without the store, can keep it.

In the **Data safety** form, the text is started by the user's own SOS and goes to a person the user chose. Google does not count that as sharing if the user expects it. Listing **Precise location** as shared is the more cautious choice.

**Content rating:** users can communicate with each other, and they can share their location. There is no public content.

**Target age:** 18 and over is the simplest choice.

**Health, finance, government, news:** none.

## 5. Store description

> TrekTalk records your trek, works with downloaded maps, and keeps your group in touch. See each other on the map, talk at the press of a button, and call your squad for help. During an SOS it can also text your position to your emergency contact. Messages in the squad are end-to-end encrypted, and there is no account and no advertising.
>
> Squad features need mobile signal or Wi-Fi. TrekTalk does not replace emergency services.

Do not promise rescue or guaranteed delivery.

## 6. Supabase before a public release

The free plan is enough for tests and a few squads ([limits](https://supabase.com/docs/guides/realtime/limits), [prices](https://supabase.com/pricing)):

- **Messages:** six people use about 15,000 an hour while recording, plus about 120 for every 10 seconds of talk. The 2 million a month last for about 130 hours of a six-person trek.
- **Speed:** six people cause about 4 messages a second. The limit is 100.
- **Pause:** a free project pauses after a week without use. For a public app, that alone is a reason for the paid plan.
- **Misuse:** `supabase/storage-limits.sql`, `supabase/chat.sql` and `supabase/photos.sql` limit what one person, one squad and everybody together can store. Somebody who creates many anonymous users could still use up the shared space for voice, photos and chat, or fill the free 500 MB with false SOS. Watch the database size in the dashboard. Before a large release, also switch on Supabase's CAPTCHA protection, which needs a change in the app.

- **Notifications:** Firebase charges nothing for them. Supabase includes 500,000 starts of the sending program each month, about 16,000 a day.

## 7. Build a version on GitHub

GitHub can build the files of a version from what is in `main`. It makes a **draft** that only you can see and that you publish yourself. It never uploads anything to Google Play.

**Once, before the first time:**

1. On GitHub, open the TrekTalk repository, then **Settings**, **Secrets and variables**, **Actions**.
2. Choose **New repository secret**. Name: `SUPABASE_URL`. Secret: the text after `SUPABASE_URL=` in the file `local.properties` in the project folder, which you can open with Notepad. Choose **Add secret**.
3. Do the same for `SUPABASE_PUBLISHABLE_KEY`. Without these two the release stops, because the app would have no squads.

Nobody can read a secret on GitHub afterwards, not even you. You can only replace it.

**For each version:**

1. Open **Actions**, then **Release**, then **Run workflow**. Leave the branch on `main`.
2. Enter the version of the app, for example `0.8.0`, and choose **Run workflow**. It takes roughly 45 minutes.
3. When everything is green, open **Releases** on the repository's first page. Read the draft, then choose **Edit** and **Publish release**, or delete it.

Pushing a tag such as `v0.8.0` does the same as steps 1 and 2.

**Signing (optional).** Without a key the files are called `UNSIGNED` and cannot be installed. You can go on signing in Android Studio as in section 2. To let GitHub do it, add four more secrets:

| Name | What goes in |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | The key file as text. Open PowerShell, enter `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\Documents\TrekTalk-key\trektalk.jks")) \| Set-Clipboard`, then paste into GitHub |
| `SIGNING_STORE_PASSWORD` | The password of the key file |
| `SIGNING_KEY_ALIAS` | The alias of the key, `key0` if you did not change it |
| `SIGNING_KEY_PASSWORD` | The password of the key |

Your key is then also at GitHub. Anyone who can change the repository could use it, so switch on two-factor login first.

**Do not mix sources on one phone.** If Google manages the signing key, the app from Google Play has a different signature from the file on GitHub. Changing from one to the other means uninstalling, and that deletes all treks.
