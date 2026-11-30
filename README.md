# AttendX — smart attendance and focus

A native Android app (Java + XML, Android Studio) for university classes. Students check in with a 6-digit code that changes every 30 seconds, and the check-in travels from the student's phone to the professor's phone over **Bluetooth**, so it only works inside the classroom. After check-in, **focus mode** tracks time away from the app and phone pickups, and the professor sees everything on a live seat map.

Mobile App & Design course project · University of Sharjah · Team: Rawan Hijazi, Hanan Khan, Iman Musharaf

---

## 1. Target user and need

| User | Need |
| --- | --- |
| **Professor** of a large class (25+ students) | Take attendance without a 10-minute roll call, stop students signing in for absent friends, and see who is actually paying attention. |
| **Student** | Check in in seconds, know where they stand with absences before a university warning, excuse an absence with proof, and stay off their phone during class. |

## 2. The three connected workflows

| # | Workflow | Steps | Expected outcome |
| --- | --- | --- | --- |
| **W1** | **Run a class and check in** | Professor starts the class → a code appears → student types the code + seat → the check-in goes to the professor's phone over Bluetooth → focus mode runs → professor ends the class | The seat lights up live on the professor's seat map; the student's focus timer starts; leaving the app longer than the grace period turns the seat **red (Distracted)**; ending the class stops focus on the student's phone. |
| **W2** | **Check my attendance and excuse an absence** | Student opens Home → sees attendance %, hours missed and warning level → opens Absence excuse → picks a missed day, takes a photo, records a voice note, writes a note → sends | The excuse is saved as **pending** and appears in History with its status. |
| **W3** | **Review and correct attendance** | Professor opens Students → list grouped by status → opens a student → accepts / rejects the excuse → can mark a student without a phone present from the seat map | The absence becomes **excused**, the student's hours missed and warning level update, and the corrected record shows everywhere. |

The workflows are connected: W1 creates the attendance records, W2 lets the student react to an absence, and W3 lets the professor decide on it.

## 3. Extra feature: absence warning levels

The app turns saved absences into the university's warning levels: every missed class = 1.5 hours.

| Hours missed | Level | Shown on |
| --- | --- | --- |
| under 6 h | On track | Home, Students list, student record |
| 6 h | **1st warning** (amber) | + a notification to the student |
| 9 h | **2nd warning** | |
| 12 h | **Withdrawal risk** (red) | |

One method, `Repo.warningLevel(hoursMissed)`, decides the level for every screen. Accepting an excuse removes that absence from the count, so the level can go down.

## 4. Screens: 6 activities, 7 fragments, 11 screens

| Activity | Screens inside it | User |
| --- | --- | --- |
| `SignInActivity` (launcher) | Welcome (intro video + permissions) · Sign in | Both |
| `StudentActivity` | Home · Focus · History (fragments, bottom navigation) | Student |
| `ExcuseActivity` | Absence excuse (camera, photo editing, voice note) | Student |
| `MapActivity` | Campus map (osmdroid, my location, directions) | Student |
| `ProfessorActivity` | Class (start class) · Seat map (fragments) | Professor |
| `AttendanceActivity` | Students list · Student record (side by side in landscape) | Professor |

Popups: the "enter code" check-in box and the room picker.

## 5. How the check-in works

1. **The code.** `CheckInCode` hashes the course ID and the current 30-second time window with SHA-256 and keeps 6 digits. Both phones calculate the same code with no internet. The previous window is also accepted, so slow typing is fine.
2. **The proof of presence.** `ClassClient` (student) connects to `ClassServer` (professor) over Bluetooth RFCOMM with a shared UUID and sends one line: `CHECKIN;U24200139;B4;482913`. Bluetooth reaches about 10 m, so a code sent to a friend at home is useless.
3. **The professor's phone decides.** It checks the code, the seat and the student again on its own database, saves the check-in and replies `OK;Rawan Hijazi;3;ontime;5` (name, minutes late, status, grace period).
4. **Live updates.** The link stays open: the student's phone reports time away (`AWAY;312;2;1`) and the professor's phone sends `END` when the class ends.

All Bluetooth work runs on background threads; results reach the screen through `Handler.post`.

## 6. Data model (SQLite + SharedPreferences)

`DbHelper` (`SQLiteOpenHelper`, version 5) creates 6 tables; `Repo` holds every SQL query; `Session` wraps SharedPreferences.

| Table | One row is | Key columns |
| --- | --- | --- |
| `users` | a student or professor | `id`, `name`, `role`, `password`, `phone`, `email` |
| `rooms` | a classroom | `name`, `rows`, `cols`, `lat`, `lng` |
| `courses` | a course section | `id`, `name`, `room`, `start_time`, `end_time`, `professor_id` |
| `checkins` | one student in one class on one day | `seat`, `time_in`, `status` (ontime / late / low = Distracted / absent / excused), `late_min`, `focus_score`, `pickups`, `away_sec` |
| `focus_sessions` | focus minutes for a day | `focused_min`, `away_sec`, `pickups` |
| `excuses` | an absence excuse | `checkin_id`, `reason`, `note`, `photo_path`, `audio_path`, `status` |

Seeded demo data: one professor class (Mobile App & Design, room M10-201, 5×5 seats), 27 students with past attendance, and the three team members with their real university IDs.

## 7. Build and run

**Requirements:** a recent Android Studio with its bundled JDK and Android SDK 37 (Java 11 source level). Phones: Android 11 (API 30) or newer. Bluetooth check-in needs **two real phones**; the emulator has no Bluetooth.

1. Clone the repository and open the project folder in Android Studio. Let Gradle sync.
2. Plug in a phone with USB debugging on (or Wi-Fi pairing) and press **Run ▶** (configuration `app`). Repeat for the second phone. The app installs as **AttendX Code**.
3. Pair the two phones once in **Settings › Bluetooth**.
4. Allow the permissions on the Welcome screen (notifications, Do Not Disturb, camera + microphone, location) and **Nearby devices** when asked.

**Demo accounts** (password `password` for all; the Demo buttons fill them in):

| Role | ID | Name |
| --- | --- | --- |
| Professor | `P1001` | Dr. Imad |
| Student | `U24200139` | Rawan Hijazi |

**Demo tip:** on the professor's Class tab set *Late after* and *Grace period* to 1 minute so lateness and Distracted show quickly. To start again from the Welcome screen with fresh demo data: Settings › Apps › AttendX Code › Storage › **Clear data**.

## 8. Manual tests

Tested on two real phones, a Samsung SM-G781B (Android 13) and an OPPO CPH2349 (Android 11), because Bluetooth can't be tested on the emulator. The demo video shows each result.

| # | Type | Steps | Expected result | Actual result |
| --- | --- | --- | --- | --- |
| 1 | Normal workflow (W1) | Professor phone: Demo professor → Start class. Student phone: Demo student → tap "Not checked in · enter code" → type the code + `A5` → Check in | Toast "Rawan Hijazi checked in at A5" on the professor's phone; seat A5 lights up on the seat map; Focus mode opens on the student's phone | Pass. Toast "Rawan Hijazi checked in at A5 (Bluetooth)", A5 lit up, Focus mode opened with Do Not Disturb on (demo video 0:55) |
| 2 | Invalid input | Student: Absence excuse → pick a day and a reason → write `sick` in the note → Send | "Please write at least 10 letters" on the note field; nothing is sent | Pass. The message appeared and the excuse was not sent until the note was longer (demo video 2:47) |
| 3 | Empty state | Professor → Students → Search → type `zz` | The list is replaced by "No students match your search" | Pass. The empty-state message replaced the list (demo video 3:32) |
| 4 | Persistence after reopening | Student sends an excuse (W2) → swipe the app away from Recents → open it again | Still signed in (Remember me); History shows the excuse as **Pending** | Pass. Reopened signed in, excuse still Pending in History (demo video 3:05) |
| 5 | Edge case for the extra feature | Rawan has 5 absences = 7.5 h = **1st warning**. Professor (same phone as the excuse) accepts her excuse for one of them | The day becomes Excused and hours missed drop to exactly 6 h (4 × 1.5). 6 h is still the 1st warning, because the rule is "6 h or more" | Pass. Toast "Excuse accepted: the absence is now excused"; hours went from 7.5 h to 6 h and the chip stayed "1st warning" (demo video 3:49) |
| 6 | Bluetooth edge case | Bluetooth off on the professor's phone (or student out of range) → Check in | "Could not reach the professor's phone. You must be in the classroom (Bluetooth range)." No check-in is saved | Pass. The error appeared and the seat stayed empty (demo video 5:28) |

## 9. Screenshots

| Professor: live seat map | Student: focus mode | Student: Home + warning |
| --- | --- | --- |
| <img src="docs/screenshots/seat_map.png" width="250" alt="Live seat map"> | <img src="docs/screenshots/focus.png" width="250" alt="Focus mode"> | <img src="docs/screenshots/home.png" width="250" alt="Home with 1st warning"> |

## 10. Project structure

```
app/src/main/java/com/attendx/app/
├── adapters/    AttendanceAdapter, CheckInAdapter, ClassAdapter, ExcuseAdapter, RoomAdapter
├── bluetooth/   ClassClient (student), ClassServer (professor)
├── data/        DbHelper, Repo, Session, CheckInCode + model classes (User, Student, Professor, Course, Room, CheckIn, Excuse)
├── professor/   ProfessorActivity, StartClassFragment, SeatMapFragment, AttendanceActivity, AttendanceFragment, StudentDetailFragment
├── student/     SignInActivity, StudentActivity, HomeFragment, FocusFragment, HistoryFragment, ExcuseActivity, MapActivity, CodeCheckIn, FocusTracker
└── ui/          Ui, Notify, RingView, WeeklySummary, Refreshable
```

All displayed text is in `res/values/strings.xml` (English) and `res/values-ar/strings.xml` (Arabic); shared styles are in `themes.xml`.

## 11. Team and contributions

| Member | ID | Contribution | Java code explained in the demo |
| --- | --- | --- | --- |
| **Rawan Hijazi** | U24200139 | Project idea, the whole Bluetooth link on both phones (student `ClassClient` and professor `ClassServer`, W1), the rotating code, the class flow from Start class to End class, connecting all screens | `ClassClient.send()` (background thread, Bluetooth socket, `Handler.post`) and `ClassServer.answer()` (the checks before OK) |
| **Hanan Khan** | U23107512 | Focus mode and the student side (W2): Home, attendance and warning display, the absence excuse with camera and voice note, pickup detection | `FocusFragment.onSensorChanged()`: accelerometer pickup detection |
| **Iman Musharaf** | U22200651 | The database and the professor side (W3): tables and queries, the students list and student record, excuse review, the warning-level extra feature, validation and testing | `Repo.hoursMissed()` + `Repo.warningLevel()`: SQL count and the warning rule |

## 12. Credits

- **AndroidX** (AppCompat, RecyclerView, ConstraintLayout) and **Material Components for Android**, Apache 2.0.
- **osmdroid**, Apache 2.0. Map data © OpenStreetMap contributors (ODbL).
- Fonts **Inter** and **Outfit**, SIL Open Font License (Google Fonts).
- Icons are vector drawables made for this project; the intro video and rain sound were generated for it.
- Bluetooth RFCOMM pattern follows the Android developer guide "Connect Bluetooth devices".
- Parts of the code and this README were drafted with help from Claude (Anthropic).

## 13. Limits and future work

- Each phone keeps its own SQLite database; a shared server would let every phone see one class.
- Bluetooth reaches roughly 10–30 m indoors, so a very large hall or the corridor outside can be edge cases.
- Our first prototype was a smart chair (pressure pad + NFC on an ESP32). The NFC reader failed before the deadline, so we moved the proof of presence to Bluetooth; the chair remains future work.
