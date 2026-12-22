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
- **Misuse:** `supabase/storage-limits.sql` limits what one person can store. Somebody who creates many anonymous users could still fill the free 500 MB. Watch the database size in the dashboard. Before a large release, also switch on Supabase's CAPTCHA protection, which needs a change in the app.
