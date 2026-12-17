# DriveGo — Smart Car Rental Android Application
**Course:** BITP 3453 – Mobile Application Development (Semester 1, 2026/2027)  
**University:** Universiti Teknikal Malaysia Melaka (UTeM)  
**Tech Stack:** Kotlin, XML (ViewBinding), Material Design 3, Room Database, LiveData, ViewModel (MVVM), WorkManager, Retrofit 2, SharedPreferences

---

## Assignment Requirements Coverage (85 Marks)

| Requirement | Marks | Implementation in DriveGo |
| :--- | :---: | :--- |
| **1. SharedPreferences** | 5 | `SessionManager.kt` — stores login session, "Remember Me" email, Dark/Light mode toggle, preferred display currency (MYR/USD/SGD), and cached exchange rates. |
| **2. Activities & Background Task** | 30 | **10 Activities** (`Splash`, `Login`, `Register`, `Main`, `CarDetail`, `Booking`, `Inspection`, `BookingHistory`, `Profile`, `AdminManageCar`) + **`RentalReminderWorker` (`WorkManager` / `CoroutineWorker`)** that periodically checks Room DB for overdue/due-soon rentals and fires Android Notifications (with a one-tap demo trigger in `BookingHistoryActivity`). |
| **3. UI/UX Design** | 15 | Material 3 theme with Light/Dark mode support, `BottomNavigationView`, `RecyclerView` cards, filter chips, `DatePickerDialog`, color-coded status badges, and clean form validation. |
| **4. Room + LiveData + ViewModel** | 30 | `AppDatabase` with 3 relational entities (`UserEntity`, `CarEntity`, `BookingEntity`), DAOs, `CarRentalRepository`, and 3 ViewModels (`UserViewModel`, `CarViewModel`, `BookingViewModel`) using reactive `LiveData` & `MediatorLiveData`/`switchMap`. |
| **5. API Configuration** | 5 | `RetrofitClient.kt` (Retrofit 2 + Gson + OkHttp) consuming two free no-key APIs: **Frankfurter API** (live MYR → USD/SGD rates) and **Open-Meteo API** (live weather at UTeM / Melaka pickup hub), with graceful offline caching. |

---

## 5-Member Module Split (For Report Structure Chart)

1. **Member 1 — Auth, Profile & SharedPreferences:** `SessionManager`, `UserEntity`, `UserDao`, `UserViewModel`, `SplashActivity`, `LoginActivity`, `RegisterActivity`, `ProfileActivity`
2. **Member 2 — Car Catalogue, Search & Filter:** `CarEntity`, `CarDao`, `CarViewModel` (search/filter), `CarAdapter`, `MainActivity`, `CarDetailActivity`
3. **Member 3 — Booking & Digital Inspection (Unique Feature):** `BookingEntity`, `BookingDao`, `BookingActivity`, `InspectionActivity` (5-point pre-pickup vehicle checklist + promo codes `UTEM10`, `FIRST20`)
4. **Member 4 — Booking History & Background Task:** `BookingViewModel`, `BookingAdapter`, `BookingHistoryActivity`, `RentalReminderWorker` (WorkManager + Notifications)
5. **Member 5 — API Integration, Admin CRUD & UI/UX:** `RetrofitClient`, `AdminManageCarActivity` (Add/Edit/Delete cars), Material 3 themes, colors & dark mode resources

---

## Demo Credentials (Pre-populated in Room DB)
* **Customer Account:** `ali@utem.edu.my` / `password123`
* **Admin Account:** `admin@utem.edu.my` / `admin123`
* **Promo Codes:** `UTEM10` (10% discount) or `FIRST20` (RM20 off)

---

## How to Open & Generate `.APK` in Android Studio
1. Open **Android Studio** → **Open** → select this `DriveGo` folder.
2. Wait for **Gradle Sync** to download dependencies (requires internet connection the first time).
3. Click **Run** to test on an Android Emulator or physical Android device.
4. To generate the `.APK` for ULearn submission:
   * Menu: **Build → Build Bundle(s) / APK(s) → Build APK(s)**
   * The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
