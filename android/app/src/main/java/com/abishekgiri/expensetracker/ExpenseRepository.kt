package com.abishekgiri.expensetracker

import java.math.BigInteger

data class HistoryFilter(
    val categoryId: Long? = null,
    val startDate: String? = null,
    val endDate: String? = null,
)

data class ScreenData(
    val categories: List<CategoryEntity>,
    val expenses: List<HistoryRow>,
) {
    val visibleTotalCents: BigInteger
        get() = expenses.sumOf { it.amountCents.toBigInteger() }
}

class ExpenseRepository(private val database: ExpenseDatabase) {
    private val dao = database.expenseDao()
    private val localUserId = 1L

    fun initialize() {
        dao.insertUser(UserEntity(localUserId, "Local user"))
    }

    fun addCategory(rawName: String) {
        val name = InputValidator.categoryName(rawName)
        database.runInTransaction {
            if (dao.categoryByName(localUserId, name) != null) {
                throw InputProblem("categoryName", "That category already exists.")
            }
            dao.insertCategory(CategoryEntity(userId = localUserId, categoryName = name))
        }
    }

    fun saveExpense(expenseId: Long?, input: ValidatedExpense) {
        database.runInTransaction {
            val merchantId = if (input.merchantName.isEmpty()) {
                null
            } else {
                dao.merchantByName(input.merchantName)?.merchantId
                    ?: dao.insertMerchant(MerchantEntity(merchantName = input.merchantName))
            }
            val expense = ExpenseEntity(
                expenseId = expenseId ?: 0,
                categoryId = input.categoryId,
                merchantId = merchantId,
                amountCents = input.amountCents,
                expenseDate = input.expenseDate,
                description = input.description,
            )
            if (expenseId == null) {
                dao.insertExpense(expense)
            } else if (dao.updateExpense(expense) != 1) {
                throw IllegalStateException("This expense no longer exists.")
            }
        }
    }

    fun deleteExpense(expenseId: Long) {
        database.runInTransaction {
            val expense = dao.expenseById(expenseId) ?: return@runInTransaction
            dao.deleteExpense(expense)
        }
    }

    fun load(filter: HistoryFilter): ScreenData = ScreenData(
        categories = dao.categories(localUserId),
        expenses = dao.history(localUserId, filter.categoryId, filter.startDate, filter.endDate),
    )
}

