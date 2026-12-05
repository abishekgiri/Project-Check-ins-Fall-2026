package com.abishekgiri.expensetracker

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

class InputProblem(val field: String, message: String) : IllegalArgumentException(message)

data class ValidatedExpense(
    val categoryId: Long,
    val amountCents: Long,
    val expenseDate: String,
    val merchantName: String,
    val description: String?,
)

data class DateRange(val startDate: String?, val endDate: String?)

object InputValidator {
    private val isoDate = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun amountCents(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) throw InputProblem("amount", "Enter an amount.")
        val value = try {
            BigDecimal(text)
        } catch (_: NumberFormatException) {
            throw InputProblem("amount", "Enter a number such as 12.50.")
        }
        if (value.scale() > 2) throw InputProblem("amount", "Use no more than two decimal places.")
        if (value.signum() <= 0) throw InputProblem("amount", "Amount must be greater than zero.")
        return try {
            value.movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            throw InputProblem("amount", "Amount is too large.")
        }
    }

    fun date(raw: String, field: String = "date"): String {
        val text = raw.trim()
        if (!isoDate.matches(text)) throw InputProblem(field, "Use a date in YYYY-MM-DD format.")
        try {
            LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (_: DateTimeParseException) {
            throw InputProblem(field, "Enter a real calendar date.")
        }
        return text
    }

    fun expense(
        amount: String,
        date: String,
        categoryId: Long?,
        merchant: String,
        description: String,
    ): ValidatedExpense {
        val cents = amountCents(amount)
        val selectedCategory = categoryId ?: throw InputProblem("category", "Choose a category.")
        val checkedDate = this.date(date)
        return ValidatedExpense(
            categoryId = selectedCategory,
            amountCents = cents,
            expenseDate = checkedDate,
            merchantName = merchant.trim(),
            description = description.trim().ifEmpty { null },
        )
    }

    fun range(start: String, end: String): DateRange {
        val checkedStart = start.trim().takeIf { it.isNotEmpty() }?.let { date(it, "startDate") }
        val checkedEnd = end.trim().takeIf { it.isNotEmpty() }?.let { date(it, "endDate") }
        if (checkedStart != null && checkedEnd != null && checkedEnd < checkedStart) {
            throw InputProblem("endDate", "End date must be on or after start date.")
        }
        return DateRange(checkedStart, checkedEnd)
    }

    fun categoryName(raw: String): String = raw.trim().also {
        if (it.isEmpty()) throw InputProblem("categoryName", "Enter a category name.")
    }
}

