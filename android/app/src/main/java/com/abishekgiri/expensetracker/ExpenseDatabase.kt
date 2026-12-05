package com.abishekgiri.expensetracker

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "User")
data class UserEntity(
    @PrimaryKey @ColumnInfo(name = "user_id") val userId: Long,
    val name: String,
)

@Entity(
    tableName = "Category",
    foreignKeys = [ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["user_id"],
        childColumns = ["user_id"],
    )],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["user_id", "category_name"], unique = true),
    ],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "category_id") val categoryId: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "category_name") val categoryName: String,
)

@Entity(tableName = "Merchant", indices = [Index(value = ["merchant_name"], unique = true)])
data class MerchantEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "merchant_id") val merchantId: Long = 0,
    @ColumnInfo(name = "merchant_name") val merchantName: String,
)

@Entity(
    tableName = "Expense",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
        ),
        ForeignKey(
            entity = MerchantEntity::class,
            parentColumns = ["merchant_id"],
            childColumns = ["merchant_id"],
        ),
    ],
    indices = [Index(value = ["category_id"]), Index(value = ["merchant_id"])],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "expense_id") val expenseId: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "merchant_id") val merchantId: Long?,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "expense_date") val expenseDate: String,
    val description: String?,
)

data class HistoryRow(
    @ColumnInfo(name = "expense_id") val expenseId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "merchant_id") val merchantId: Long?,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "expense_date") val expenseDate: String,
    val description: String?,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "merchant_name") val merchantName: String?,
)

@Dao
interface ExpenseDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertUser(user: UserEntity): Long

    @Insert
    fun insertCategory(category: CategoryEntity): Long

    @Query("SELECT * FROM Category WHERE user_id = :userId ORDER BY category_name COLLATE NOCASE")
    fun categories(userId: Long): List<CategoryEntity>

    @Query("SELECT * FROM Category WHERE user_id = :userId AND category_name = :name COLLATE NOCASE LIMIT 1")
    fun categoryByName(userId: Long, name: String): CategoryEntity?

    @Insert
    fun insertMerchant(merchant: MerchantEntity): Long

    @Query("SELECT * FROM Merchant WHERE merchant_name = :name COLLATE NOCASE LIMIT 1")
    fun merchantByName(name: String): MerchantEntity?

    @Insert
    fun insertExpense(expense: ExpenseEntity): Long

    @Update
    fun updateExpense(expense: ExpenseEntity): Int

    @Delete
    fun deleteExpense(expense: ExpenseEntity): Int

    @Query("SELECT * FROM Expense WHERE expense_id = :expenseId LIMIT 1")
    fun expenseById(expenseId: Long): ExpenseEntity?

    // LEFT JOIN is required: an expense with a NULL merchant_id must remain in history.
    @Query("""
        SELECT e.expense_id, e.category_id, e.merchant_id, e.amount_cents,
               e.expense_date, e.description, c.category_name, m.merchant_name
        FROM Expense AS e
        JOIN Category AS c ON c.category_id = e.category_id
        LEFT JOIN Merchant AS m ON m.merchant_id = e.merchant_id
        WHERE c.user_id = :userId
          AND (:categoryId IS NULL OR e.category_id = :categoryId)
          AND (:startDate IS NULL OR e.expense_date >= :startDate)
          AND (:endDate IS NULL OR e.expense_date <= :endDate)
        ORDER BY e.expense_date DESC, e.expense_id DESC
    """)
    fun history(
        userId: Long,
        categoryId: Long?,
        startDate: String?,
        endDate: String?,
    ): List<HistoryRow>
}

@Database(
    entities = [UserEntity::class, CategoryEntity::class, MerchantEntity::class, ExpenseEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao

    companion object {
        const val FILE_NAME = "personal-expenses.db"

        // Room models PKs, FKs and unique indexes. A trigger adds the positive-amount
        // rule because Room's Entity annotation has no CHECK-constraint parameter.
        val positiveAmountGuard = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.execSQL("""
                    CREATE TRIGGER expense_positive_insert
                    BEFORE INSERT ON Expense
                    WHEN NEW.amount_cents <= 0
                    BEGIN SELECT RAISE(ABORT, 'amount_cents must be positive'); END
                """.trimIndent())
                db.execSQL("""
                    CREATE TRIGGER expense_positive_update
                    BEFORE UPDATE OF amount_cents ON Expense
                    WHEN NEW.amount_cents <= 0
                    BEGIN SELECT RAISE(ABORT, 'amount_cents must be positive'); END
                """.trimIndent())
            }
        }

        fun open(context: Context): ExpenseDatabase =
            Room.databaseBuilder(context.applicationContext, ExpenseDatabase::class.java, FILE_NAME)
                .addCallback(positiveAmountGuard)
                .build()
    }
}

