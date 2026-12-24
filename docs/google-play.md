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
| Which data? | **User IDs**, for app functionality, required |
| Is it encrypted on the way? | Yes |
| Can users ask for deletion? | Yes, through the contact address in the privacy policy |
| Location, voice, name | Google's page says that end-to-end encrypted data need not be listed if nobody in between can read it. This applies to what goes to the squad. Listing it anyway is the more cautious choice |

The map server sees which parts of the map are loaded. That can hint at a rough area. If you are unsure whether to list **Approximate location**, list it.

**Foreground service, type location** ([Google](https://support.google.com/googleplay/android-developer/answer/13392821)):

> The user taps "Start trek" to record a route, or starts an SOS. The service records the position while the screen is locked and shares it with the group the user has joined. A notification is visible the whole time. It stops when the user taps "Finish trek".

Google may ask for a short video of this.

**Location permission:** only while in use. The app does not ask for background location.

**Content rating:** users can communicate with each other, and they can share their location. There is no public content.

**Target age:** 18 and over is the simplest choice.

**Health, finance, government, news:** none.

## 5. Store description

> TrekTalk records your trek, works with downloaded maps, and keeps your group in touch. See each other on the map, talk at the press of a button, and call your squad for help. Messages are end-to-end encrypted, and there is no account and no advertising.
>
> Squad features need mobile signal or Wi-Fi. TrekTalk does not replace emergency services.

Do not promise rescue or guaranteed delivery.

## 6. Supabase before a public release

The free plan is enough for tests and a few squads ([limits](https://supabase.com/docs/guides/realtime/limits), [prices](https://supabase.com/pricing)):

- **Messages:** six people use about 15,000 an hour while recording, plus about 120 for every 10 seconds of talk. The 2 million a month last for about 130 hours of a six-person trek.
- **Speed:** six people cause about 4 messages a second. The limit is 100.
- **Pause:** a free project pauses after a week without use. For a public app, that alone is a reason for the paid plan.
- **Misuse:** `supabase/storage-limits.sql` and `supabase/chat.sql` limit what one person, one squad and everybody together can store. Somebody who creates many anonymous users could still use up the shared space for voice and chat, or fill the free 500 MB with false SOS. Watch the database size in the dashboard. Before a large release, also switch on Supabase's CAPTCHA protection, which needs a change in the app.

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
