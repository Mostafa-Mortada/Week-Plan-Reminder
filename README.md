<div align="center">

# WeekPlan

<p>
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Android-API%2024%E2%80%9337-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android API 24-37" />
  <img src="https://img.shields.io/badge/Flutter-02569B?style=for-the-badge&logo=flutter&logoColor=white" alt="Flutter" />
  <img src="https://img.shields.io/badge/Dart-0175C2?style=for-the-badge&logo=dart&logoColor=white" alt="Dart" />
  <img src="https://img.shields.io/badge/Room%20DB-4285F4?style=for-the-badge&logo=sqlite&logoColor=white" alt="Room Database" />
  <img src="https://img.shields.io/badge/Material%203-757575?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3" />
  <img src="https://img.shields.io/badge/Gemini%20AI-8E75B2?style=for-the-badge&logo=googlegemini&logoColor=white" alt="Gemini AI" />
  <img src="https://img.shields.io/badge/Gradle-02303A?style=for-the-badge&logo=gradle&logoColor=white" alt="Gradle" />
</p>

**Organize your hours, optimize your week.**

A weekly planner and reminder app built with native **Kotlin (Android)** and an embedded **Flutter** Week Overview module — all shipped together as a **single APK**. It helps you organize your Saturday–Friday week, get timely reminders, and manage events by **text or voice (English & Arabic)** through a built-in Gemini AI assistant.

</div>

---

## Demo Video

<div align="center">

<a href="https://drive.google.com/file/d/1L3RysevCI1ehutNjrs3v8pfAY756PTMP/view?usp=drive_link">
  <img src="docs/media/commercial-thumbnail.png" alt="Watch the WeekPlan Commercial Video" width="720" />
</a>

<br />

**[▶ Watch Demo Video on Google Drive](https://drive.google.com/file/d/1L3RysevCI1ehutNjrs3v8pfAY756PTMP/view?usp=drive_link)**

</div>

---

## Screenshots

All four screens below share one cohesive **Saturday–Friday week (Dec 19 – 25, 2026)**, focused on **Wednesday, Dec 23**, showcasing recurring events, custom reminder offsets, overlap detection, Week Overview analytics, and English/Arabic AI assistant actions.

<div align="center">
<table>
  <tr>
    <td align="center" width="500">
      <div align="center"><b>Home (Today Dashboard)</b></div>
      <br />
      <img src="docs/screenshots/home.png" alt="Home (Today Dashboard)" width="280" />
    </td>
    <td align="center" width="500">
      <div align="center"><b>Weekly Planner</b></div>
      <br />
      <img src="docs/screenshots/planner.png" alt="Weekly Planner" width="280" />
    </td>
  </tr>
  <tr>
    <td align="center" width="500">
      <div align="center"><b>AI Assistant Chat (Text &amp; Voice)</b></div>
      <br />
      <img src="docs/screenshots/ai-assistant-chat.png" alt="AI Assistant Chat" width="280" />
    </td>
    <td align="center" width="500">
      <div align="center"><b>Week Overview (Embedded Flutter)</b></div>
      <br />
      <img src="docs/screenshots/week-overview.png" alt="Week Overview (Embedded Flutter)" width="280" />
    </td>
  </tr>
</table>
</div>

---

## Features

- **Today Dashboard (Home)** — See what's happening now or coming up next, finished-event badges, overlap indicators, daily event count, quick actions (`+ Add Event`, `View Week`), and your full schedule for the day at a glance.
- **Weekly Planner (Saturday–Friday)** — Browse Saturday–Friday agendas with `Prev / Today / Next` week switching, relative week chips, overlap badges, and per-day `+` event creation.
- **Week Overview (Embedded Flutter)** — Interactive **SAT–FRI** bar chart with summary stats (`total events`, `busiest day`, `free days`), week navigation buttons, and **tappable event cards that navigate straight to native Event Details**. Runs inside the same APK over a `MethodChannel`, so there's no second APK to install.
- **Event Details & Safe Deletion** — Dedicated back navigation, full metadata display (date, time, repeat rule, reminder, notes), editing, and series-safe delete confirmation.
- **Recurring Events & Exact Reminders** — Schedule non-repeating, daily, or custom-weekday repeats, pick a default reminder offset in Settings, and keep alarms accurate even after reboots, app updates, or time zone changes.
- **AI Assistant (Text & Voice, English & Arabic)** — Chat with a Gemini-powered assistant (via OkHttp) using typing or voice input (`Mic: EN` / `Mic: عربي`) to check your schedule, find free time, or create, edit, and delete events — with an interactive **Confirmation Gate** before any edit or deletion goes through. Supports right-to-left Arabic rendering seamlessly.

---

## Project Structure

```text
.
├── app/                     # Native Android app (Kotlin, Room, Alarms, Assistant, UI)
│   └── src/main/java/com/weekplan/reminders/
│       ├── assistant/       # Chat UI (text + voice, EN/AR), agent loop, tools, Gemini client
│       ├── dashboard/       # Today screen
│       ├── data/            # Room database, DAOs, repositories, recurrence logic
│       ├── planner/         # Weekly planner (Sat–Fri) + WeekOverviewActivity (Flutter host)
│       ├── reminders/       # Alarm scheduling, broadcast receiver, notifications
│       ├── settings/        # Reminder defaults & notification/alarm permissions
│       └── ui/              # Custom views, dialogs, and controls
├── flutter_week_overview/   # Embedded Flutter module (built as an AAR into :app)
│   ├── assets/fonts/        # Bundled Space Grotesk & JetBrains Mono fonts
│   ├── lib/                 # Week Overview screen, theme, data channel, Sat–Fri week logic
│   └── test/                # Flutter unit and widget tests
├── docs/
│   ├── media/               # commercial-thumbnail.png for the demo video preview
│   └── screenshots/         # home.png, planner.png, week-overview.png, ai-assistant-chat.png
└── README.md
```

---

## Getting Started

### Prerequisites

- **Android Studio** with Android SDK installed
- **JDK 21** (Gradle toolchain)
- **Flutter SDK** (for building the embedded Week Overview module)

### Optional: Enable the AI Assistant

Add your Gemini API key to `local.properties` in the project root (this file is gitignored):

```properties
GEMINI_API_KEY=your_api_key_here
```

Without a key, everything else in the app still works normally.

### Build the Single APK

1. **Build the embedded Flutter module (AAR)** — you only need to re-run this when you change files inside `flutter_week_overview/`:

   ```bash
   cd flutter_week_overview
   flutter pub get
   flutter build aar
   cd ..
   ```

2. **Build or run the Android app** — open the project in Android Studio and hit **Run**, or use Gradle from the root folder:

   ```bash
   ./gradlew :app:assembleDebug
   ```

   *(On Windows PowerShell/CMD, use `.\gradlew.bat :app:assembleDebug`.)*

   For a release build:

   ```bash
   ./gradlew :app:assembleRelease
   ```

The native app and the Flutter Week Overview screen are bundled together into one APK under `app/build/outputs/apk/`.

---

## Running Tests

**Android unit tests** (101 tests):

```bash
./gradlew :app:testDebugUnitTest
```

**Flutter analysis and tests** (16 tests):

```bash
cd flutter_week_overview
flutter analyze
flutter test
```

---

## Team

- Moustafa Mortada
- Mohamed Ahmed
- Ammar Mohamed
- Omar Karam
- Salma Khaled
