# Project Check-ins: Fall 2026

- [Check-in 1: Scope, Schema, and Strategy](Abishek_Giri_CS665_Checkin_1.md)
- [Check-in 2: Normalization and Architectural Evolution](Abishek_Giri_CS665_Checkin_2.md)
- [Check-in 3: Integration and Demonstration](Abishek_Giri_CS665_Checkin_3.md)

## Run the Android app on a Mac

1. Install Android Studio with Android SDK Platform **35** and SDK Build Tools **35.0.0**. The project uses JDK **17**, Gradle **8.9**, Android Gradle Plugin **8.7.3**, and Kotlin **2.0.21**.
2. In Android Studio, choose **Open** and select this repository's `android/` folder. Let Gradle sync. If Android Studio asks for a Gradle JDK, choose JDK 17. It will create `android/local.properties` with the SDK path.
3. Open **Device Manager**, create a phone emulator with an Android API 35 image, and start it. A physical Android device can also be used.
4. Choose the `app` run configuration and press **Run**. The app starts with one local profile and an empty expense history on a fresh install.
5. To run automated checks in Terminal, open `android/` and run `./gradlew assembleDebug testDebugUnitTest lintDebug`. Test reports appear under `app/build/reports/tests/testDebugUnitTest/`; the debug APK appears under `app/build/outputs/apk/debug/`.

For the demo, create a new virtual phone in Device Manager. Use that phone throughout T1–T9. For T8, force-stop the app in Android Settings and open it again from the launcher.

## T1–T9 demonstration

[Download the captioned demo (MP4, about 1½ minutes)](demo/Checkin_3_T1-T9.mp4?raw=true). It opens with a sample week of student purchases. The T1–T9 run starts at 0:07 and follows the table below.

On a Mac, press Shift+Command+5 and record the emulator and Database Inspector together. Run the cases below in order.

| Case | What to tap or enter | What should appear |
| --- | --- | --- |
| T1 | Add `Food`, then `Transport` under Categories. Try adding `Food` again. Open the expense Category picker. | Both categories appear; duplicate Food shows a message; only one Food exists. |
| T2 | Add expense: amount `12.50`, date `2026-09-18`, Food, merchant `Corner Cafe`, description `Coffee`. Tap **Save expense**. | One Coffee row; Food and Corner Cafe shown; visible total `$12.50`. |
| T3 | Add `2.50`, `2026-09-20`, Transport, leave Merchant blank, description `Bus fare`. Save. | Both rows appear; Bus fare says `No merchant`; visible total `$15.00`. |
| T4 | Try amount blank, `abc`, `0`, `-1`, and `1.234`, pressing Save each time. If the numeric keyboard blocks `abc`, show that and explain the validator test also rejects it. | Each attempt shows an error; no extra row; total stays `$15.00`. |
| T5 | Try a valid amount and date with **Choose category** selected. Then choose a category and enter `2026-02-30`. Save each time. | Missing category and invalid date are rejected; no extra row. |
| T6 | Tap **Edit** on Coffee, change amount to `10.00`, and tap **Update expense**. | Two rows remain; total becomes `$12.50`. |
| T7 | Select Food in Category filter, tap **Apply filters**. Clear filters, enter start and end `2026-09-20`, apply. Add Food while that range is active, apply. Clear filters. Finally try start `2026-09-21`, end `2026-09-20`. | Food `$10.00`; Sep 20 Bus fare `$2.50`; both filters no rows and `$0.00`; cleared two rows and `$12.50`; reversed range shows an error. |
| T8 | Close the app and relaunch it **without clearing app data**. | Coffee and Bus fare are still there; total `$12.50`. |
| T9 | Tap **Delete** on Coffee and confirm. | Only Bus fare remains; total `$2.50`. Food and Corner Cafe still exist in SQLite. |

### Show the underlying SQL

While the app is running, open **View → Tool Windows → App Inspection → Database Inspector**, select `personal-expenses.db`, and open a new query tab. After T3, run:

```sql
SELECT COUNT(*) AS expense_count FROM Expense;
SELECT e.expense_id, e.description, c.category_name, m.merchant_name
FROM Expense AS e
JOIN Category AS c ON c.category_id = e.category_id
LEFT JOIN Merchant AS m ON m.merchant_id = e.merchant_id;
```

Run those queries one at a time. The count should be `2`. The second query should return Coffee and Bus fare, with a `NULL` merchant for Bus fare. During the abstraction explanation, show `ExpenseDatabase.positiveAmountGuard` and run these queries one at a time:

```sql
SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'Expense';
SELECT name, sql FROM sqlite_master WHERE type = 'trigger' AND tbl_name = 'Expense';
```

Explain that Room generated the foreign keys but no `CHECK` for a positive amount; the trigger enforces that rule for direct SQL writes. The isolated before/after evidence and exact results are in [Check-in 3](Abishek_Giri_CS665_Checkin_3.md#5-a-real-room-abstraction-roadblock). The [recorded emulator demonstration](demo/Checkin_3_T1-T9.mp4) shows the UI cases.

After T9, run `SELECT category_name FROM Category;` and `SELECT merchant_name FROM Merchant;` to show that Food and Corner Cafe remain.

Android documentation: [install Android Studio](https://developer.android.com/studio), [record the emulator screen](https://developer.android.com/studio/run/emulator-record-screen), and [run SQL in Database Inspector](https://developer.android.com/studio/inspect/database).

