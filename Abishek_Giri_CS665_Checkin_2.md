# Personal Expense Tracker: Project Check-in 2

CS 665 Introduction to Database Systems | Fall 2026<br>
Abishek Kumar Giri | Wichita State University

## 1 How the design changed from Check-in 1

Check-in 1 used three tables: `User`, `Category`, and `Expense`. Each expense had a category, and each category belonged to a user. The app could record expenses, filter them by category or date, and show a spending total. I am keeping those features.

For this check-in, I updated the schema in two small ways. First, I added an optional `Merchant` table so the app can record where a purchase happened. Several expenses can use the same merchant. Second, I removed `user_id` from `Expense`. In Check-in 1, `Expense` stored both `category_id` and `user_id`, but `Category` already stores the user for each `category_id`. The app can find an expense's user by joining `Expense` to `Category`. This removes a repeated fact.

The app is still for one local profile on an Android device. It does not add sign-in, cloud storage, or bank connections.

## 2 Updated ER diagram

```mermaid
erDiagram
    USER ||--o{ CATEGORY : owns
    CATEGORY ||--o{ EXPENSE : groups
    MERCHANT o|--o{ EXPENSE : appears_on

    USER {
        INTEGER user_id PK
        TEXT name
    }
    CATEGORY {
        INTEGER category_id PK
        INTEGER user_id FK
        TEXT category_name
    }
    MERCHANT {
        INTEGER merchant_id PK
        TEXT merchant_name
    }
    EXPENSE {
        INTEGER expense_id PK
        INTEGER category_id FK
        INTEGER merchant_id FK
        INTEGER amount_cents
        TEXT expense_date
        TEXT description
    }
```

One user can own many categories. One category can group many expenses. Each expense has one category, so its user is known through that category. A merchant can appear on many expenses, but an expense may have no merchant if the user does not enter one.

## 3 Normalization with the same sample data

I use the following combined table only to demonstrate normalization. It is not the three-table schema I submitted for Check-in 1. The example uses the same three purchases in every step.

### Step 1: First Normal Form (1NF)

Each cell contains one value, and `expense_id` identifies one row. There are no lists of categories or merchants inside a cell, so this table is in 1NF.

| expense_id | user_id | user_name | category_id | category_name | merchant_id | merchant_name | amount_cents | expense_date | description |
| ---: | ---: | --- | ---: | --- | ---: | --- | ---: | --- | --- |
| 1001 | 1 | Abishek | 2 | Food | 10 | Corner Cafe | 1250 | 2026-09-18 | Coffee |
| 1002 | 1 | Abishek | 2 | Food | 10 | Corner Cafe | 900 | 2026-09-19 | Snack |
| 1003 | 1 | Abishek | 3 | Transport | 11 | City Bus | 250 | 2026-09-20 | Bus fare |

The table still repeats `Abishek`, `Food`, and `Corner Cafe`. Being in 1NF does not remove those repeated facts.

### Step 2: Second Normal Form (2NF)

The key is the single column `expense_id`. A partial dependency would require a key with more than one column. Because this key has only one column, the 1NF table already meets 2NF. The table and its values do not change:

| expense_id | user_id | user_name | category_id | category_name | merchant_id | merchant_name | amount_cents | expense_date | description |
| ---: | ---: | --- | ---: | --- | ---: | --- | ---: | --- | --- |
| 1001 | 1 | Abishek | 2 | Food | 10 | Corner Cafe | 1250 | 2026-09-18 | Coffee |
| 1002 | 1 | Abishek | 2 | Food | 10 | Corner Cafe | 900 | 2026-09-19 | Snack |
| 1003 | 1 | Abishek | 3 | Transport | 11 | City Bus | 250 | 2026-09-20 | Bus fare |

The remaining problem is that some columns depend on other non-key columns, such as `category_name` depending on `category_id`.

### Step 3: Third Normal Form (3NF)

I separate facts about users, categories, merchants, and expenses. The three purchases still have the same amounts, dates, descriptions, categories, and merchants.

**User**

| user_id (PK) | name |
| ---: | --- |
| 1 | Abishek |

**Category**

| category_id (PK) | user_id (FK) | category_name |
| ---: | ---: | --- |
| 2 | 1 | Food |
| 3 | 1 | Transport |

**Merchant**

| merchant_id (PK) | merchant_name |
| ---: | --- |
| 10 | Corner Cafe |
| 11 | City Bus |

**Expense**

| expense_id (PK) | category_id (FK) | merchant_id (FK) | amount_cents | expense_date | description |
| ---: | ---: | ---: | ---: | --- | --- |
| 1001 | 2 | 10 | 1250 | 2026-09-18 | Coffee |
| 1002 | 2 | 10 | 900 | 2026-09-19 | Snack |
| 1003 | 3 | 11 | 250 | 2026-09-20 | Bus fare |

Joining `Expense` with `Category`, `User`, and `Merchant` gives back the same three combined rows. The split has not lost a purchase or changed a value. `Expense` no longer repeats the user's ID because `Category` supplies it.

## 4 Functional dependencies and anomalies

The important dependencies are:

- `user_id` → `name`
- `category_id` → `user_id`, `category_name`
- `merchant_id` → `merchant_name`
- `expense_id` → `category_id`, `merchant_id`, `amount_cents`, `expense_date`, `description`

In the combined 1NF table, `expense_id` also determines the user, category, and merchant names, but it does so through their IDs. Those are transitive dependencies. The 3NF tables keep each fact in the table identified by its own key.

The combined table shows three possible problems:

- **Update:** `Corner Cafe` appears in two rows. If its name changes and only one row is updated, the two rows disagree. In 3NF, the name is updated once in `Merchant`.
- **Delete:** Deleting expense 1003 would also remove the only row showing `City Bus`. In 3NF, the merchant can remain even if that expense is deleted.
- **Insert:** A user could not add a new category to the combined table without also inventing an expense. In 3NF, a category can be added before any expense uses it.

Check-in 1 already avoided repeating category names in `Expense` and used a two-column foreign key to prevent an expense from using another user's category. Its remaining repeated value was `Expense.user_id`: `category_id` already identified the category's owner. The updated design removes that extra copy instead of pretending the first schema had all the problems of the combined example.

## 5 Updated SQL schema and data integrity

```sql
PRAGMA foreign_keys = ON;

CREATE TABLE User (
    user_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL
);

CREATE TABLE Category (
    category_id INTEGER PRIMARY KEY,
    user_id INTEGER NOT NULL,
    category_name TEXT NOT NULL,
    UNIQUE (user_id, category_name),
    FOREIGN KEY (user_id) REFERENCES User(user_id)
);

CREATE TABLE Merchant (
    merchant_id INTEGER PRIMARY KEY,
    merchant_name TEXT NOT NULL UNIQUE
);

CREATE TABLE Expense (
    expense_id INTEGER PRIMARY KEY,
    category_id INTEGER NOT NULL,
    merchant_id INTEGER,
    amount_cents INTEGER NOT NULL CHECK (amount_cents > 0),
    expense_date TEXT NOT NULL,
    description TEXT,
    FOREIGN KEY (category_id) REFERENCES Category(category_id),
    FOREIGN KEY (merchant_id) REFERENCES Merchant(merchant_id)
);
```

The primary keys identify rows. The foreign keys require each expense to use an existing category and, when entered, an existing merchant. `amount_cents > 0` rejects zero or negative expenses. `UNIQUE (user_id, category_name)` prevents the same user from creating two categories with the same name. Dates remain ISO text (`YYYY-MM-DD`); the Android app should validate them before saving. SQLite foreign-key enforcement must be enabled for each connection when running this SQL directly.

The original history query filtered `Expense.user_id = 1`. After removing that column, it filters through `Category` instead:

```sql
SELECT e.expense_id, e.amount_cents, e.expense_date, e.description
FROM Expense AS e
JOIN Category AS c ON e.category_id = c.category_id
WHERE c.user_id = 1;
```

The other queries that filter by user need the same join. The app's main purpose and the five features from Check-in 1 remain the same.

## 6 Troubleshooting reflection

The hardest part was deciding whether `Expense` still needed `user_id`. In Check-in 1, I stored both `user_id` and `category_id` in `Expense` and used a two-column foreign key to make sure they agreed. I followed `category_id` to `Category` and saw that it already tells me the user. I removed the extra `user_id` from `Expense` and changed the history query to join `Category` when filtering by user. I compared the same three purchases before and after the change to make sure the amounts, dates, and categories stayed the same. Before using this design in Room, I would also test invalid foreign keys.

## References

- Android Developers. “Save data in a local database using Room.” https://developer.android.com/training/data-storage/room
- SQLite Documentation. “SQLite Foreign Key Support.” https://www.sqlite.org/foreignkeys.html
