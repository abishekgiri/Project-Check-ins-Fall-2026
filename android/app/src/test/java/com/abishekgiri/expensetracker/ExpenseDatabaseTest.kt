package com.abishekgiri.expensetracker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpenseDatabaseTest {
    private lateinit var context: Context
    private lateinit var db: ExpenseDatabase
    private lateinit var repository: ExpenseRepository

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .addCallback(ExpenseDatabase.positiveAmountGuard)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db)
        repository.initialize()
    }

    @After fun tearDown() { db.close() }

    private fun addCategories() {
        repository.addCategory("Food")
        repository.addCategory("Transport")
    }

    private fun category(name: String): Long =
        db.expenseDao().categories(1).single { it.categoryName == name }.categoryId

    private fun add(
        description: String,
        category: String,
        merchant: String,
        date: String,
        amount: String,
    ) {
        repository.saveExpense(
            null,
            InputValidator.expense(amount, date, category(category), merchant, description),
        )
    }

    @Test fun T1_categoriesAppearAndDuplicateIsRejected() {
        addCategories()
        assertEquals(listOf("Food", "Transport"), db.expenseDao().categories(1).map { it.categoryName })
        assertThrows(InputProblem::class.java) { repository.addCategory(" Food ") }
        assertEquals(2, db.expenseDao().categories(1).size)
    }

    @Test fun T2_to_T7_T9_savedRowsOptionalMerchantFiltersEditAndDelete() {
        addCategories()
        add("Coffee", "Food", "Corner Cafe", "2026-09-18", "12.50")
        assertEquals(1250L.toBigInteger(), repository.load(HistoryFilter()).visibleTotalCents)

        add("Bus fare", "Transport", "", "2026-09-20", "2.50")
        val both = repository.load(HistoryFilter())
        assertEquals(2, both.expenses.size)
        assertEquals(1500L.toBigInteger(), both.visibleTotalCents)
        assertTrue(both.expenses.any { it.description == "Bus fare" && it.merchantName == null })

        val coffee = both.expenses.single { it.description == "Coffee" }
        repository.saveExpense(
            coffee.expenseId,
            InputValidator.expense("10.00", "2026-09-18", category("Food"), "Corner Cafe", "Coffee"),
        )
        assertEquals(2, repository.load(HistoryFilter()).expenses.size)
        assertEquals(1250L.toBigInteger(), repository.load(HistoryFilter()).visibleTotalCents)

        val food = repository.load(HistoryFilter(categoryId = category("Food")))
        assertEquals(listOf("Coffee"), food.expenses.map { it.description })
        assertEquals(1000L.toBigInteger(), food.visibleTotalCents)

        val september20 = repository.load(HistoryFilter(startDate = "2026-09-20", endDate = "2026-09-20"))
        assertEquals(listOf("Bus fare"), september20.expenses.map { it.description })
        assertEquals(250L.toBigInteger(), september20.visibleTotalCents)

        val noMatch = repository.load(HistoryFilter(
            categoryId = category("Food"), startDate = "2026-09-20", endDate = "2026-09-20",
        ))
        assertTrue(noMatch.expenses.isEmpty())
        assertEquals(0L.toBigInteger(), noMatch.visibleTotalCents)
        assertEquals(1250L.toBigInteger(), repository.load(HistoryFilter()).visibleTotalCents)

        repository.deleteExpense(coffee.expenseId)
        val remaining = repository.load(HistoryFilter())
        assertEquals(listOf("Bus fare"), remaining.expenses.map { it.description })
        assertEquals(250L.toBigInteger(), remaining.visibleTotalCents)
        assertNotNull(db.expenseDao().categoryByName(1, "Food"))
        assertNotNull(db.expenseDao().merchantByName("Corner Cafe"))
    }

    @Test fun generatedSchemaHasForeignKeysUniqueIndexesAndPositiveAmountTriggers() {
        val sqlite = db.openHelper.writableDatabase
        val foreignParents = mutableSetOf<String>()
        sqlite.query("PRAGMA foreign_key_list('Expense')").use { cursor ->
            while (cursor.moveToNext()) foreignParents.add(cursor.getString(cursor.getColumnIndexOrThrow("table")))
        }
        assertEquals(setOf("Category", "Merchant"), foreignParents)

        val categorySql = sqlite.query("SELECT sql FROM sqlite_master WHERE type='index' AND tbl_name='Category'")
        categorySql.use { cursor ->
            var foundUnique = false
            while (cursor.moveToNext()) {
                val sql = cursor.getString(0) ?: continue
                if (sql.contains("UNIQUE") && sql.contains("user_id") && sql.contains("category_name")) {
                    foundUnique = true
                }
            }
            assertTrue(foundUnique)
        }
        sqlite.query("SELECT sql FROM sqlite_master WHERE type='index' AND tbl_name='Merchant'").use { cursor ->
            var foundUnique = false
            while (cursor.moveToNext()) {
                val sql = cursor.getString(0) ?: continue
                if (sql.contains("UNIQUE") && sql.contains("merchant_name")) foundUnique = true
            }
            assertTrue(foundUnique)
        }
        sqlite.query("SELECT name FROM sqlite_master WHERE type='trigger' AND tbl_name='Expense'").use { cursor ->
            val names = mutableSetOf<String>()
            while (cursor.moveToNext()) names.add(cursor.getString(0))
            assertEquals(setOf("expense_positive_insert", "expense_positive_update"), names)
        }

        repository.addCategory("Food")
        val foodId = category("Food")
        assertThrows(Exception::class.java) {
            sqlite.execSQL("INSERT INTO Expense (category_id, amount_cents, expense_date) VALUES (999, 100, '2026-09-18')")
        }
        assertThrows(Exception::class.java) {
            sqlite.execSQL("INSERT INTO Expense (category_id, merchant_id, amount_cents, expense_date) VALUES ($foodId, 999, 100, '2026-09-18')")
        }
        assertThrows(Exception::class.java) {
            sqlite.execSQL("INSERT INTO Expense (category_id, amount_cents, expense_date) VALUES ($foodId, 0, '2026-09-18')")
        }
        assertEquals(0, repository.load(HistoryFilter()).expenses.size)
        sqlite.execSQL("INSERT INTO Expense (category_id, amount_cents, expense_date) VALUES ($foodId, 100, '2026-09-18')")
        assertThrows(Exception::class.java) {
            sqlite.execSQL("UPDATE Expense SET amount_cents = 0 WHERE category_id = $foodId")
        }
        assertEquals(100L.toBigInteger(), repository.load(HistoryFilter()).visibleTotalCents)
    }

    @Test fun roomGeneratedTableNeedsExplicitPositiveAmountGuard() {
        // Isolated diagnostic: inspect Room's generated table before the app's callback is added.
        val plain = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val plainSqlite = plain.openHelper.writableDatabase
        val tableSql = plainSqlite.query(
            "SELECT sql FROM sqlite_master WHERE name='Expense' AND type='table'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getString(0)
        }
        println("ROOM_TABLE_SQL=$tableSql")
        assertFalse(tableSql.contains("CHECK"))
        plainSqlite.execSQL("INSERT INTO User (user_id, name) VALUES (1, 'Local user')")
        plainSqlite.execSQL("INSERT INTO Category (category_id, user_id, category_name) VALUES (1, 1, 'Food')")
        val invalidInsert = "INSERT INTO Expense (category_id, amount_cents, expense_date) VALUES (1, 0, '2026-09-18')"
        plainSqlite.execSQL(invalidInsert)
        val before = plainSqlite.query("SELECT COUNT(*) FROM Expense WHERE amount_cents <= 0").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        println("UNGUARDED_ZERO_OR_NEGATIVE_ROWS=$before")
        assertEquals(1, before)
        plain.close()

        val guardedSqlite = db.openHelper.writableDatabase
        guardedSqlite.execSQL("INSERT INTO Category (category_id, user_id, category_name) VALUES (1, 1, 'Food')")
        val error = assertThrows(Exception::class.java) { guardedSqlite.execSQL(invalidInsert) }
        println("GUARDED_INSERT_ERROR=${error.message}")
        val after = guardedSqlite.query("SELECT COUNT(*) FROM Expense WHERE amount_cents <= 0").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        println("GUARDED_ZERO_OR_NEGATIVE_ROWS=$after")
        assertEquals(0, after)
    }

    @Test fun T8_fileDatabaseKeepsRowsAfterCloseAndReopen() {
        val name = "checkin3-persistence-test.db"
        context.deleteDatabase(name)
        var fileDb = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
            .addCallback(ExpenseDatabase.positiveAmountGuard)
            .allowMainThreadQueries()
            .build()
        val first = ExpenseRepository(fileDb)
        first.initialize()
        first.addCategory("Food")
        first.addCategory("Transport")
        val foodId = fileDb.expenseDao().categoryByName(1, "Food")!!.categoryId
        val transportId = fileDb.expenseDao().categoryByName(1, "Transport")!!.categoryId
        first.saveExpense(null, InputValidator.expense("10.00", "2026-09-18", foodId, "Corner Cafe", "Coffee"))
        first.saveExpense(null, InputValidator.expense("2.50", "2026-09-20", transportId, "", "Bus fare"))
        fileDb.close()

        fileDb = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
            .addCallback(ExpenseDatabase.positiveAmountGuard)
            .allowMainThreadQueries()
            .build()
        val restored = ExpenseRepository(fileDb).load(HistoryFilter())
        assertEquals(2, restored.expenses.size)
        assertEquals(1250L.toBigInteger(), restored.visibleTotalCents)
        fileDb.close()
        assertTrue(context.deleteDatabase(name))
    }
}

