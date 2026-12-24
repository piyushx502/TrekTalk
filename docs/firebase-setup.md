# Connecting Firebase

For the owner. Firebase is used **only** to wake phones for notifications. Supabase stays the server. What it is for is in the [spec](../specs/features/0019-notifications.md).

The menu names were compared with Google's and Supabase's help pages on 24 December 2026. They change now and then. If something looks different, stop and send Claude a picture, but **never a picture of a key**.

| | Part A: the app's file | Part B: the server's key |
|---|---|---|
| Name | `google-services.json` | A long name ending in `.json` |
| Secret? | No, but it stays out of Git | **Yes. Whoever has it can send notifications in TrekTalk's name** |
| Where it goes | The folder `app` | Only into Supabase |
| When | Now | As step 12 of [the database file for the notifications](phone-tests.md#the-database-file-for-the-notifications) |

## Part A: now (about 10 minutes)

**Add the app**

1. Open [console.firebase.google.com](https://console.firebase.google.com) and choose your TrekTalk project.
2. On the project's first page, choose **Add app**, then the **Android** sign. If an Android app with the name `com.trektalk.app` is already there, go to step 6.
3. **Android package name:** enter exactly this, in small letters and without a space:

   ```
   com.trektalk.app
   ```

   Check it letter by letter. If you notice a mistake later, add the app again with the right name.
4. **App nickname:** `TrekTalk`, or leave it empty. If the page asks for a **SHA-1** certificate, leave it empty. Notifications do not need it.
5. Choose **Register app**.
6. Choose **Download google-services.json**. If you have left this page: the settings sign, **Project settings**, the card **Your apps**, `com.trektalk.app`, then **google-services.json**.
7. Google then shows pages about adding an SDK and code. **Ignore them** and choose **Next** until you are back in the console. Claude does that part. You do not need Google Analytics, billing or a paid plan either.

**Put the file in its place**

8. Open the TrekTalk project folder in the Windows Explorer, then the folder `app` in it. It is the right one if you see `build.gradle.kts` and a folder `src`.
9. Move the file from **Downloads** into it.

**Check it**

10. The name must be exactly `google-services.json`. If it is `google-services (1).json`, rename it. Only the exact name is kept out of Git.
11. Right-click it, then **Open with** and **Notepad**. Press Ctrl+F and look for `com.trektalk.app`. It should be found after the word `package_name`. Close Notepad without saving.
12. Tell Claude: "The Firebase file is in the app folder." Do not paste its content.

Nothing changes in the app yet. If you lose the file, download it again as in step 6.

## Part B: the server's key (about 15 minutes)

Do this only when Claude says that the server part is ready, as step 12 of [the database file for the notifications](phone-tests.md#the-database-file-for-the-notifications).

The server needs a key to be allowed to send. You make a user for the server that can **only** send notifications, and put its key into Supabase.

**Rules for this key**

- Never send it to anybody, also not to Claude, and never put it into a chat, an email or a picture.
- Never save it in the project folder, on GitHub or in a cloud folder such as OneDrive.
- After part B there is no copy on your PC. That is right: if you need a key again, you make a new one.

**Make the user for the server**

1. Open [console.cloud.google.com/iam-admin/serviceaccounts](https://console.cloud.google.com/iam-admin/serviceaccounts). Sign in with the same Google account. At the top, choose the same project as in Firebase.
2. Choose **Create service account**. Name: `trektalk-notifications`. Then **Create and continue**.
3. In the list of roles, search for **Firebase Cloud Messaging API Admin** and choose it. Take care to pick exactly this one. Then **Continue** and **Done**.

**Open the place in Supabase first,** so that the key lies around only for a moment

4. In a second tab, open [supabase.com/dashboard](https://supabase.com/dashboard), choose the TrekTalk project, then **Edge Functions** and **Secrets**.
5. Enter this as **Key**, and leave **Value** empty for now:

   ```
   FCM_SERVICE_ACCOUNT
   ```

**Make the key and move it**

6. Back in the Google tab, choose the email address of `trektalk-notifications`, then **Keys**, **Add key**, **Create new key**, **JSON** and **Create**. A file is downloaded. Google never shows it again.
7. In **Downloads**, right-click the new file, then **Open with** and **Notepad**. Press Ctrl+A, then Ctrl+C.
8. In the Supabase tab, click into **Value**, press Ctrl+V and choose **Save**. The list should now show `FCM_SERVICE_ACCOUNT`.

**Clean up at once**

9. Close the tab in Notepad, then Notepad. Do not save.
10. In **Downloads**, click the file once, press **Shift+Delete** and confirm. This way it does not go to the recycle bin.
11. Press **Windows+V**. If a list opens, choose **Clear all**. If Windows offers to switch the list on, close it.
12. Go on with step 13 of [the database file for the notifications](phone-tests.md#the-database-file-for-the-notifications). The check there shows whether Google accepts the key, without showing the key.

**If Google says that keys are not allowed,** a rule of an organisation blocks it. Stop and tell Claude. Do not switch off any rule.

## If the key was seen by somebody

Also do this if you are only unsure. No message can be read with the key, but somebody could send false notifications.

1. Open the same page as in step 1 of part B and choose the email address of `trektalk-notifications`, then **Keys**.
2. Choose **Delete** beside the key and confirm. This cannot be undone. From then on, closed phones get no notifications until step 4 is done. Everything else keeps working.
3. Access that was already handed out with the key can go on for a short time. If somebody is misusing it right now, delete the whole service account and start part B again from step 1.
4. Do steps 4 to 11 of part B again. Saving under the same name replaces the old key. Then do steps 13 to 16 of [the database file for the notifications](phone-tests.md#the-database-file-for-the-notifications) to check it.
5. Tell Claude that the key was replaced, not what it was.
