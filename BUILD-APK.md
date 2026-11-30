# Desk AI Buddy: get the APK from GitHub

This folder is the whole project. GitHub builds the APK for you, free, in about 5 minutes.

## Upload everything

1. Open your repository on github.com.
2. Click **Add file > Upload files**.
3. Unzip this project on your computer. Open the unzipped folder, press **Ctrl + A** to select everything inside it, and drag it all into the GitHub page. Drag the contents, not the outer folder.
4. Wait until the upload finishes, then click **Commit changes**.

Files with the same name are replaced. New files are added. Nothing else in your repository needs to change.

## Get the APK

1. Open the **Actions** tab. A run called **Build APK** starts by itself.
2. Wait for the green tick (3 to 6 minutes).
3. Click the run, scroll down to **Artifacts**, and download **DeskAIBuddy-apk**.
4. Unzip it. Inside is `app-debug.apk`. Copy it to the phone and install it over the old app.

If the run shows a red cross, open it, click the red step, and send the error text to Claude.

## The `cloudflare` folder

`cloudflare/worker.js` is the program you paste into your Cloudflare Worker. GitHub does not use it. It is here so you always have a copy. `cloudflare/SETUP.md` explains how to set up the Worker.

## Build on a computer instead

Install Android Studio, choose **Open**, pick this folder, wait for the sync, then **Build > Build APK(s)**.
