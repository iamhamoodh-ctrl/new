# Desk AI Buddy: set up the Worker

`worker.js` is the whole brain: it shows the screen and talks to Google's Gemini AI. The Android app (APK) is only a window that opens the Worker's address.

Cloudflare sometimes renames buttons. If one is not where this guide says, look for the closest name.

## 1. Get a Gemini key (free)

1. Go to **aistudio.google.com** and sign in with a Google account.
2. Click **Get API key**, then **Create API key**.
3. Copy the key and keep it private. Do not share it or post it anywhere.

## 2. Create the Worker

1. In Cloudflare, open **Workers & Pages** and click **Create application**.
2. Choose the **Hello World** starter. Name it `deskbuddy`. Click **Deploy**.
3. Click **Edit code**. Click inside the editor, press **Ctrl + A**, press Delete, then paste the whole of `worker.js`.
4. Click **Deploy** again.

Do not use your older `padikkalam` Worker. That is a different project.

## 3. Add the two secrets

1. Open the `deskbuddy` Worker and go to **Settings**, then **Variables and Secrets**.
2. Click **Add**. Choose type **Secret**. Name: `GEMINI_API_KEY`. Value: the key from step 1.
3. Add a second secret. Name: `ACCESS_CODE`. Value: a code you invent (at least 8 letters and numbers). You will type it on the phone.
4. Click **Deploy** so the secrets take effect.

## 4. Open it

Your address is shown on the Worker page. It should look like `deskbuddy.iamhamoodh.workers.dev`.

1. Open it in Chrome on the phone, or type it into the Desk AI Buddy app.
2. Enter your access code and your city.
3. Go to **Settings > Test connection**. Every line should say OK.

## If Test connection shows a problem

| Message | What to do |
| --- | --- |
| ACCESS_CODE secret is missing | Redo step 3 and deploy again |
| GEMINI_API_KEY secret is missing | Redo step 3 and deploy again |
| Gemini says the API key is not valid | Make a new key in step 1 and replace the secret |
| Gemini does not know this model name | Add a plain variable named `GEMINI_MODEL` with a current Gemini model name from ai.google.dev/gemini-api/docs/models |
| Gemini says the free limit is used up | Wait a minute and try again |
| Could not find a place called ... | Change the city name in Settings |

## Using it

- **Home:** big clock, greeting, weather and three suggestions. Tap a suggestion or the round microphone to talk.
- **Menu:** tap the grid button at the top left, or swipe down from the top edge. It holds Ask, Weather, Timer, Maps, Photos, Settings and Dim screen.
- **Back:** the Back arrow, or the phone's Back button, goes back one screen.
- **Instant answers:** time, date, weather (for your city or another city) and timers are answered straight away, without using the AI.
- **Study help:** open Ask and choose Study help for step-by-step explanations.

## Photos

1. Menu > Photos > **Add photos**, then choose pictures from the phone.
2. They become the background on Home and the picture frame when the screen is idle.
3. Photos stay on the phone only. They are shrunk to save space, up to 40 photos.
4. In the Android app, Add photos needs the updated `MainActivity.java` (see below). In Chrome it works already.

## Hands-free

1. Settings > Voice > turn on **Hands-free**. Allow the microphone if asked.
2. Say "Hey Buddy" and then your question. You can also say "Hey Buddy" first, wait for "Yes?", then ask.
3. After an answer you can ask a follow-up straight away, without the wake word.
4. Change the wake word in Settings if "Buddy" is not heard well.

This is not like a real Echo Show microphone. The phone listens through Google's speech service, so it needs the internet, the screen must stay on, and the microphone is on the whole time. Some phones make a small beep each time listening restarts. If it is not reliable, turn Hands-free off and tap the microphone instead.

## Update the Android app

Upload this whole project to GitHub as described in `BUILD-APK.md` in the main folder. GitHub then builds a new APK in about 5 minutes (Actions tab). The new app includes Add photos and a Back button that works inside the app.

## Not included

Wake word that works with the screen off, Gemini Live voice, music, and smart home control.
