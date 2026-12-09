# NewsRadar (parts 1 + 2)

Android app (Java + XML, X-style dark design) + small Python backend.
The app shows important news only, rated 0-15, with its sources, and notifies you from score 10.

```
Android app ──HTTP──> Python backend (FastAPI) ──> Google News RSS (EN / FR / AR)
     │                        └──> Gemini free tier: score 0-15, markets moved, short explanations
     └── WorkManager (~every 15 min) → notification when score >= 10
```

## 1. Start the backend

```bash
cd backend
python3 -m venv venv && source venv/bin/activate
pip install -r requirements.txt
export GEMINI_API_KEY="your free key from Google AI Studio"   # optional: without it a keyword score is used
uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

Check it: http://localhost:8000/feed?topics=economy,energy&lang=en

## 2. Create the Android project

1. Android Studio > New Project > **Empty Views Activity**: name `NewsRadar`, package **`com.newsradar.app`**, language **Java**, minimum SDK **24**.
2. Delete the generated `MainActivity.java`, `res/layout/activity_main.xml`, `res/values/colors.xml`,
   `res/values/themes.xml` and the whole **`res/values-night/themes.xml`** file (it would override our dark theme).
3. Copy the content of `android/app/src/main/` of this zip into your project's `app/src/main/`
   (`java`, `res`, `AndroidManifest.xml`). Keep your generated `mipmap` icons.
4. Open `app/build.gradle(.kts)` and make sure these are in `dependencies` (Kotlin DSL shown; in Groovy use `implementation 'group:name:version'`):

```kotlin
implementation("androidx.appcompat:appcompat:1.7.0")
implementation("com.google.android.material:material:1.12.0")
implementation("androidx.recyclerview:recyclerview:1.3.2")
implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
implementation("androidx.work:work-runtime:2.9.1")
implementation("com.squareup.retrofit2:retrofit:2.11.0")
implementation("com.squareup.retrofit2:converter-gson:2.11.0")
implementation("com.squareup.okhttp3:okhttp:4.12.0")
```

5. Sync Gradle, run on an emulator. The emulator reaches your laptop at `http://10.0.2.2:8000` (the default).
   On a real phone, open Settings in the app and enter `http://<your laptop IP>:8000` (same Wi-Fi).

## How the app behaves

| Where | What |
|-------|------|
| Feed | Chips: All, Politics (always there), then the topics you chose. Pull down to refresh. Each card shows source, time, score badge, the AI's one-line reason and the markets it can move. |
| Story | Source with a link to the original, then two buttons: **Search more** and **What happened in the world because of it**. The answer comes with its related sources. |
| Notifications | Only from score 10: 10-11 WATCH (yellow, quiet), 12-13 HIGH (orange, sound), 14-15 CRITICAL (red, sound + vibration). One channel per level, so you can change each sound in the phone settings. Max 3 per check, never twice for the same story. |
| Settings | Language (English / Français / العربية, Arabic switches to right-to-left), country (which Google News edition), topics, server address. |

## Test the notifications quickly

Real stories rated 10+ are not constant, and Android checks in the background at most every 15 minutes.
To test now, temporarily:

1. In `util/Prefs.java` set `NOTIFY_MIN = 5`.
2. In `MainActivity.onCreate` add:
   `WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(NewsWorker.class).build());`
   (imports `androidx.work.WorkManager`, `androidx.work.OneTimeWorkRequest`, `com.newsradar.app.work.NewsWorker`).
3. Put both back when you are done.

## Good to know

- The AI scores come from Gemini's free tier. Model names and free limits change: if `/feed` shows no explanations, check the model name in Google AI Studio and set `GEMINI_MODEL`.
- A story's "why" and the two answers are written by the AI from headlines only, so they are a quick read, not a verified analysis. Always check the source link.
- `usesCleartextTraffic="true"` in the manifest is for local testing. Remove it when the backend is on https.
- Hosting: the backend needs no database, so a free host such as Render works. Then put its https address in Settings.
