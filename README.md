 <p align="center">
  <img src="assets/newsradar-banner.png" width="100%" alt="NewsRadar Banner">
</p>

# 📡 NewsRadar

### Stay informed. Focus on what matters.

**NewsRadar** is an intelligent Android news application designed to help users stay informed without being overwhelmed by information.

Instead of showing endless news articles, NewsRadar collects news based on your interests, analyzes their importance, and highlights the stories that matter most.

Politics is always included, ensuring that important political and global events are never missed.

<p align="center">
  <img src="assets/newsradar-showcase.png" width="85%" alt="NewsRadar Smartphone Showcase">
</p>

---

## ✨ Main Features

- 📰 **Personalized News Feed** – Receive news based on your selected interests.
- 🌍 **Political News Always Included** – Stay updated on important political events.
- 🤖 **AI-Powered Analysis** – Gemini evaluates news importance using a score from 0 to 15.
- 📊 **Market Impact Detection** – Identify potential relevance to oil, gold, stocks, currencies, and cryptocurrency.
- 🔔 **Smart Notifications** – Get notified about important stories.
- 🔎 **More Context** – Explore additional information and related news sources.
- 🌐 **Multilingual Support** – English, French, and Arabic.
- 🌙 **Dark Interface** – A modern, dark-themed user experience.
- ⚙️ **Customizable Settings** – Configure your language, country, topics, and backend address.

---

## 🧠 How NewsRadar Works

NewsRadar combines an Android application, a Python backend, Google News RSS, and Gemini AI.

```text
                 ┌──────────────────────┐
                 │    Android App       │
                 │      Java + XML      │
                 └──────────┬───────────┘
                            │
                         HTTP API
                            │
                 ┌──────────▼───────────┐
                 │    Python Backend    │
                 │    News Processing   │
                 └──────────┬───────────┘
                            │
               ┌────────────┴────────────┐
               │                         │
       ┌───────▼────────┐       ┌────────▼────────┐
       │ Google News RSS│       │   Gemini AI     │
       │ News Collection│       │ Importance Score│
       └───────┬────────┘       └────────┬────────┘
               │                         │
               └────────────┬────────────┘
                            │
                 ┌──────────▼───────────┐
                 │  Personalized Feed   │
                 │  News + Explanations │
                 └──────────┬───────────┘
                            │
                 ┌──────────▼───────────┐
                 │ Android Notifications│
                 └──────────────────────┘
```

### News Importance Scoring

Each story receives an importance score between 0 and 15.

| Score | Level | Meaning |
|---|---|---|
| 0–9 | Normal | General news |
| 10–11 | WATCH | Important news |
| 12–13 | HIGH | Very important news |
| 14–15 | CRITICAL | Critical news |

Gemini AI analyzes headlines when an API key is configured. If AI analysis is unavailable, the backend uses a keyword-based scoring system.

---

## 🛠️ Technologies Used

| Component | Technology |
|---|---|
| Mobile Application | Android |
| Programming Language | Java |
| User Interface | XML |
| Backend | Python |
| AI Integration | Google Gemini API |
| News Collection | Google News RSS |
| Background Tasks | Android WorkManager |
| HTTP Communication | Retrofit |
| Data Format | JSON |

---

## 📂 Project Structure

```text
NewsRadar/
│
├── assets/
│   ├── newsradar-banner.png
│   └── newsradar-showcase.png
│
├── 1_copy_into_app_src_main/
│   ├── AndroidManifest.xml
│   ├── java/
│   └── res/
│
├── 2_backend/
│   ├── main.py
│   ├── server.py
│   └── requirements.txt
│
├── backend/
│   ├── main.py
│   └── server.py
│
├── 3_add_to_build_gradle.txt
├── START_HERE.txt
├── README.md
└── .gitignore
```

---

## 🚀 Getting Started

### 1. Requirements

Before starting, make sure you have:

- Android Studio
- Python 3
- Git
- An Android emulator or physical Android device

### 2. Clone the Repository

```bash
git clone https://github.com/Nassir1-1/NewsRadar.git
cd NewsRadar
```

### 3. Start the Python Backend

The `2_backend` folder contains two backend implementations.

**Option A — Lightweight Python server (recommended for a quick start)**

This version uses Python's standard library and does not require installing additional packages.

```bash
cd 2_backend
python server.py
```

The server starts on port 8000.

If Gemini is not configured through an environment variable, the server can ask for your API key when it starts. You can press Enter to use keyword-based scoring instead.

Check the server:

```text
http://localhost:8000/health
```

**Option B — FastAPI backend**

If you prefer the FastAPI implementation:

```bash
cd 2_backend
python -m venv venv
```

On Windows:

```bash
venv\Scripts\activate
```

On Linux/macOS:

```bash
source venv/bin/activate
```

Install the requirements:

```bash
pip install -r requirements.txt
```

Configure your Gemini API key if you have one.

Windows CMD:

```cmd
set GEMINI_API_KEY=YOUR_API_KEY
```

Linux/macOS:

```bash
export GEMINI_API_KEY="YOUR_API_KEY"
```

Start FastAPI:

```bash
uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

### 4. Configure the Android Application

1. Open Android Studio.
2. Create a new project using **Empty Views Activity**.
3. Set the project name to `NewsRadar`.
4. Use Java as the programming language.
5. Use the package name `com.newsradar.app`.
6. Set the minimum SDK to API 24.
7. Open the generated Android project.
8. Copy the contents of `1_copy_into_app_src_main/` into your project's `app/src/main/` folder.
9. Replace the generated files when Android Studio asks.
10. Open `3_add_to_build_gradle.txt` and add the listed dependencies to your app-level `build.gradle.kts`.
11. Sync Gradle and run the application.

### 5. Connect the Android App to the Backend

When using the Android Emulator, use:

```text
http://10.0.2.2:8000
```

When using a physical Android device:

1. Connect your phone and computer to the same Wi-Fi network.
2. Find your computer's local IP address.
3. Enter the backend address in the application's Settings.

Example:

```text
http://192.168.1.10:8000
```

Replace the example IP with your computer's actual local IP address.

---

## 📱 Application Features

### Personalized News Feed

Users can select topics that interest them, such as:

- Economy
- Technology
- Business
- Energy
- Cryptocurrency
- Science
- Health
- Sports
- Entertainment
- World News

Political news is included automatically.

### AI News Analysis

NewsRadar uses Gemini AI to evaluate the importance of news headlines and provide short explanations.

The backend can also identify potentially affected markets.

### Notifications

The Android application uses WorkManager for background news monitoring.

Important stories can trigger notifications according to their importance level.

### News Context

Users can explore additional information about a story and discover related reports from other sources.

### Multilingual Experience

The application supports:

- English 🇬🇧
- French 🇫🇷
- Arabic 🇹🇳

Arabic uses a right-to-left interface.

---

## 🔐 Security and Privacy

- Keep your Gemini API key private.
- Never upload API keys or passwords to GitHub.
- Use HTTPS when deploying the backend publicly.
- The local HTTP configuration is intended for development and testing.

---

## ⚠️ Important Notes

- NewsRadar collects headlines and related information through Google News RSS.
- AI-generated explanations are based on available headlines and should not be treated as verified reporting.
- Importance scores are estimates, not guarantees of future events or market movements.
- Gemini availability and usage limits depend on Google's current API policies.
- Without Gemini, the backend can fall back to keyword-based scoring.

---

## 🔮 Future Improvements

Potential future development includes:

- More advanced personalized recommendations.
- Improved news classification.
- Additional news sources.
- More detailed notification customization.
- Improved AI-generated summaries.
- Cloud deployment and backend optimization.

---

## 👨‍💻 Author

**Nassir Chikrouhou**

Computer Science Student | Android Developer | Machine Learning Enthusiast

GitHub: [@Nassir1-1](https://github.com/Nassir1-1)

---

<p align="center">
  <b>NewsRadar — Stay informed. Focus on what matters.</b>
</p>