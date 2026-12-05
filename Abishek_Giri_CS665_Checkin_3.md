# Personal Expense Tracker: Project Check-in 3

CS 665 Introduction to Database Systems | Fall 2026<br>
Abishek Kumar Giri | Wichita State University

## 1 App and database

The offline Kotlin app uses Room to store one local user, categories, merchants, and expenses in SQLite. The app can add categories, add and edit expenses, delete expenses, filter history by category and date, and show the total for the expenses currently visible. Clearing the filters shows the overall total again.

The database follows Check-in 2. `Expense` has a required `category_id` and an optional `merchant_id`. History finds the expense owner through `Category.user_id`. Category names are unique within a user, and merchant names are unique. The app trims names and reuses an existing merchant when the same name is entered again.

| Part | Job |
| --- | --- |
| `MainActivity` | Shows the form, filters, visible total, and history; displays validation and save results. |
| `InputValidator` | Checks amount, date, category selection, and filter dates before writing. |
| `ExpenseRepository` | Runs saves and edits in a transaction and loads the current history. |
| `ExpenseDao` | Gives Room the insert, update, delete, join and filter queries. |
| `ExpenseDatabase` | Defines the four entities and adds a trigger for positive amounts. |

Room's generated `Expense` table has foreign keys to `Category` and `Merchant`. Room generated unique indexes for `(user_id, category_name)` and `merchant_name`. The Room tests also read the SQLite schema directly.

## 2 One save and read walkthrough

For the Coffee example, create the Food category. In the Add expense form, enter `12.50`, `2026-09-18`, Food, Corner Cafe, and Coffee. Tapping **Save expense** starts the following steps.

1. `MainActivity` sends the form values to `InputValidator`. It converts `12.50` to the integer `1250` using `BigDecimal`, checks the date, and requires a category.
2. On a background worker, `ExpenseRepository.saveExpense` starts a Room transaction. It finds Corner Cafe in `Merchant` or inserts it, then inserts the expense with Food's `category_id` and the merchant's ID. A failed insert rolls the whole transaction back.
3. The activity reloads history from Room. The history query joins `Expense` to `Category` and **left joins** `Merchant`, so an expense with no merchant still appears. The screen adds the integer cents in those returned rows. With no matches, the total is $0.00.
4. The screen shows Coffee with Food and Corner Cafe, and **Total of visible expenses: $12.50**.

Editing uses the same validation and transaction path but updates the saved expense ID. Deleting removes only the expense; its category and merchant remain. The single local profile is inserted only if missing, so reopening the app does not clear expenses.

## 3 Input validation and data integrity

| Input | Rule and message |
| --- | --- |
| Amount | Blank, nonnumeric, zero, negative, and more than two decimal places are rejected. A valid value is converted to whole cents without floating-point arithmetic. |
| Category | One saved category must be selected before an expense is written. Blank category names and duplicates are rejected. |
| Expense date | Must be a real date written exactly as `YYYY-MM-DD`. |
| Date filters | Either date can be blank. If both are present, the end must be on or after the start. An invalid range leaves the current filter unchanged. |
| Merchant and description | Optional. Names and descriptions are trimmed. A blank merchant becomes `NULL`. |

An invalid form displays a message and returns before scheduling a database write. Room foreign keys protect category and merchant references. Unique indexes protect stored names. A SQLite trigger rejects an `amount_cents` value of zero or less even if a write bypasses the form.

## 4 Required test cases and results

The Gradle wrapper built the debug app and test APK. All ten JVM tests passed (five validation tests and five Robolectric tests). Android lint reported zero errors and 54 warnings. Two Espresso instrumentation runs exercised T1–T9 through the UI on a new Android 15 (API 35) virtual phone. Between runs, the app process was force-stopped and relaunched with its SQLite file intact.

| Case | Expected result | Automated actual result | Device actual / status |
| --- | --- | --- | --- |
| T1 | Food and Transport appear; a second Food is rejected. | Both categories were returned; duplicate Food was rejected; count stayed 2. | Pass. Food and Transport were selectable. Adding Food again showed the duplicate message. |
| T2 | Coffee ($12.50) is one row; visible total $12.50. | One saved row and `1250` cents total. | Pass. Coffee appeared at $12.50. |
| T3 | Bus fare ($2.50) has no merchant, remains visible; two rows total $15.00. | Two rows returned; Bus fare's merchant was `NULL`; total `1500` cents. | Pass. Both rows appeared, including Bus fare with “No merchant”. Total $15.00. |
| T4 | Blank, `abc`, `0`, `-1`, and `1.234` do not save; total stays $15.00. | Validator rejected all five values. | Pass. All five attempts were rejected. After each, both original rows and $15.00 remained. |
| T5 | Missing category and invalid date do not save. | Validator rejected missing category, `2026-02-30`, and non-ISO date text. | Pass. Both errors appeared. The two rows still totaled $15.00. |
| T6 | Coffee changes to $10.00; two rows total $12.50. | Update kept two rows; total became `1250` cents. | Pass. Editing Coffee left two rows totaling $12.50. |
| T7 | Food $10.00; Sep 20 $2.50; both filters $0.00; cleared $12.50; reversed dates rejected. | The filtered rows totaled `1000`, `250`, `0`, and `1250` cents; validator rejected the reversed range. | Pass. Totals were $10.00, $2.50, $0.00 and $12.50 in order. The reversed range showed an error. |
| T8 | After closing and reopening, both rows and $12.50 remain. | A file-backed Room database reopened with two rows and `1250` cents. | Pass. A new app process displayed Coffee and Bus fare, totaling $12.50. |
| T9 | Deleting Coffee leaves Bus fare and $2.50; Food and Corner Cafe remain. | One Bus fare row and `250` cents remained; Category and Merchant rows still existed. | Pass. Only Bus fare and $2.50 remained. Direct SQL on the emulator database copy confirmed Food and Corner Cafe still existed. |

An additional Room test checked that SQLite created the two expense foreign keys, the category and merchant unique indexes, and the positive-amount triggers. It also tried invalid direct SQL inserts and an invalid update.

## 5 A real Room abstraction roadblock

**Action and expectation.** Check-in 2 requires positive amounts. The diagnostic opens a Room database without the app callback and inspects the generated table.

```sql
SELECT sql FROM sqlite_master
WHERE name = 'Expense' AND type = 'table';
```

**Actual result.** The result included `amount_cents INTEGER NOT NULL`, but no `CHECK` clause:

```sql
CREATE TABLE `Expense` (`expense_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category_id` INTEGER NOT NULL, `merchant_id` INTEGER, `amount_cents` INTEGER NOT NULL, `expense_date` TEXT NOT NULL, `description` TEXT, FOREIGN KEY(`category_id`) REFERENCES `Category`(`category_id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`merchant_id`) REFERENCES `Merchant`(`merchant_id`) ON UPDATE NO ACTION ON DELETE NO ACTION )
```

With a local user and Food category in that database, the test runs the following SQL.

```sql
INSERT INTO Expense (category_id, amount_cents, expense_date)
VALUES (1, 0, '2026-09-18');
SELECT COUNT(*) FROM Expense WHERE amount_cents <= 0;
```

The insert succeeded and the count returned **1**. This showed that Room's entity definition alone did not enforce the positive-amount rule. UI validation would prevent ordinary users from entering zero, but a direct database write could still store it.

**Fix and repeat test.** `ExpenseDatabase.positiveAmountGuard` creates `BEFORE INSERT` and `BEFORE UPDATE` triggers when the app database is first created. The insert trigger is:

```sql
CREATE TRIGGER expense_positive_insert
BEFORE INSERT ON Expense
WHEN NEW.amount_cents <= 0
BEGIN SELECT RAISE(ABORT, 'amount_cents must be positive'); END;
```

The test repeats the same insert against a fresh database opened with the app callback. SQLite returned `amount_cents must be positive (code 1811 SQLITE_CONSTRAINT_TRIGGER)`, and the count of zero-or-negative expenses was **0**. A separate test also rejected an `UPDATE` that tried to change a valid amount to zero. The test `ExpenseDatabaseTest.roomGeneratedTableNeedsExplicitPositiveAmountGuard` prints both counts and the SQLite error to the Gradle test report.

## 6 Demo video

[Download the captioned Android demo (MP4, about 1½ minutes)](demo/Checkin_3_T1-T9.mp4?raw=true). The opening shows a fictional week of student spending in the app. At 0:07, the walkthrough switches to the fresh profile used for T1–T9. Captions explain each action alongside the original Espresso recording, with pauses to read the results. The video is silent. Section 5 covers the SQL diagnostic.

In the first T4 run the test expected the blank-field message for `abc`. Espresso supplied the letters and the form correctly displayed “Enter a number such as 12.50.” The test now checks that message. A later attempt lost the foreground activity while navigating to Edit. The final run centered controls before tapping and allowed space for system bars. Both test groups passed on the fresh recording.
