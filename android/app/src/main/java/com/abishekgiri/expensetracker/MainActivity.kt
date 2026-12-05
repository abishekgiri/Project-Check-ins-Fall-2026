package com.abishekgiri.expensetracker

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var database: ExpenseDatabase
    private lateinit var repository: ExpenseRepository

    private lateinit var mainScroll: ScrollView
    private lateinit var expenseFormSection: LinearLayout
    private lateinit var newCategoryName: EditText
    private lateinit var categoryMessage: TextView
    private lateinit var formTitle: TextView
    private lateinit var amountInput: EditText
    private lateinit var dateInput: EditText
    private lateinit var categorySpinner: Spinner
    private lateinit var merchantInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var saveExpenseButton: Button
    private lateinit var cancelEditButton: Button
    private lateinit var formMessage: TextView
    private lateinit var filterCategorySpinner: Spinner
    private lateinit var startDateInput: EditText
    private lateinit var endDateInput: EditText
    private lateinit var filterMessage: TextView
    private lateinit var totalText: TextView
    private lateinit var emptyText: TextView
    private lateinit var historyList: LinearLayout

    private var categories: List<CategoryEntity> = emptyList()
    private var editingExpenseId: Long? = null
    private var activeFilter = HistoryFilter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        ViewCompat.setOnApplyWindowInsetsListener(mainScroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        database = ExpenseDatabase.open(this)
        repository = ExpenseRepository(database)

        findViewById<Button>(R.id.addCategoryButton).setOnClickListener { addCategory() }
        saveExpenseButton.setOnClickListener { saveExpense() }
        cancelEditButton.setOnClickListener { clearExpenseForm() }
        findViewById<Button>(R.id.applyFiltersButton).setOnClickListener { applyFilters() }
        findViewById<Button>(R.id.clearFiltersButton).setOnClickListener { clearFilters() }

        worker.execute {
            try {
                repository.initialize()
                runOnUiThread { refresh() }
            } catch (error: Exception) {
                runOnUiThread { formMessage.text = "Could not open the local database: ${error.message}" }
            }
        }
    }

    private fun bindViews() {
        mainScroll = findViewById(R.id.mainScroll)
        expenseFormSection = findViewById(R.id.expenseFormSection)
        newCategoryName = findViewById(R.id.newCategoryName)
        categoryMessage = findViewById(R.id.categoryMessage)
        formTitle = findViewById(R.id.formTitle)
        amountInput = findViewById(R.id.amountInput)
        dateInput = findViewById(R.id.dateInput)
        categorySpinner = findViewById(R.id.categorySpinner)
        merchantInput = findViewById(R.id.merchantInput)
        descriptionInput = findViewById(R.id.descriptionInput)
        saveExpenseButton = findViewById(R.id.saveExpenseButton)
        cancelEditButton = findViewById(R.id.cancelEditButton)
        formMessage = findViewById(R.id.formMessage)
        filterCategorySpinner = findViewById(R.id.filterCategorySpinner)
        startDateInput = findViewById(R.id.startDateInput)
        endDateInput = findViewById(R.id.endDateInput)
        filterMessage = findViewById(R.id.filterMessage)
        totalText = findViewById(R.id.totalText)
        emptyText = findViewById(R.id.emptyText)
        historyList = findViewById(R.id.historyList)
    }

    private fun addCategory() {
        val name = newCategoryName.text.toString()
        try {
            InputValidator.categoryName(name)
        } catch (problem: InputProblem) {
            newCategoryName.error = problem.message
            categoryMessage.text = problem.message
            return
        }
        findViewById<Button>(R.id.addCategoryButton).isEnabled = false
        worker.execute {
            try {
                repository.addCategory(name)
                runOnUiThread {
                    newCategoryName.text.clear()
                    categoryMessage.text = "Category added."
                    findViewById<Button>(R.id.addCategoryButton).isEnabled = true
                }
                runOnUiThread { refresh() }
            } catch (error: Exception) {
                runOnUiThread {
                    val message = error.message ?: "Could not add category."
                    newCategoryName.error = message
                    categoryMessage.text = message
                    findViewById<Button>(R.id.addCategoryButton).isEnabled = true
                }
            }
        }
    }

    private fun saveExpense() {
        val input = try {
            InputValidator.expense(
                amount = amountInput.text.toString(),
                date = dateInput.text.toString(),
                categoryId = selectedCategoryId(categorySpinner),
                merchant = merchantInput.text.toString(),
                description = descriptionInput.text.toString(),
            )
        } catch (problem: InputProblem) {
            showExpenseProblem(problem)
            return
        }
        val idToUpdate = editingExpenseId
        saveExpenseButton.isEnabled = false
        formMessage.text = "Saving..."
        worker.execute {
            try {
                repository.saveExpense(idToUpdate, input)
                runOnUiThread {
                    clearExpenseForm()
                    formMessage.text = if (idToUpdate == null) "Expense saved." else "Expense updated."
                    saveExpenseButton.isEnabled = true
                }
                runOnUiThread { refresh() }
            } catch (error: Exception) {
                runOnUiThread {
                    formMessage.text = error.message ?: "Could not save expense."
                    saveExpenseButton.isEnabled = true
                }
            }
        }
    }

    private fun showExpenseProblem(problem: InputProblem) {
        formMessage.text = problem.message
        when (problem.field) {
            "amount" -> amountInput.apply { error = problem.message; requestFocus() }
            "date" -> dateInput.apply { error = problem.message; requestFocus() }
            "category" -> categorySpinner.requestFocus()
        }
    }

    private fun applyFilters() {
        val range = try {
            InputValidator.range(startDateInput.text.toString(), endDateInput.text.toString())
        } catch (problem: InputProblem) {
            filterMessage.text = problem.message
            val field = if (problem.field == "startDate") startDateInput else endDateInput
            field.error = problem.message
            field.requestFocus()
            return
        }
        activeFilter = HistoryFilter(
            categoryId = selectedCategoryId(filterCategorySpinner),
            startDate = range.startDate,
            endDate = range.endDate,
        )
        filterMessage.text = "Filters applied. Total shows visible expenses only."
        refresh()
    }

    private fun clearFilters() {
        activeFilter = HistoryFilter()
        filterCategorySpinner.setSelection(0)
        startDateInput.text.clear()
        endDateInput.text.clear()
        filterMessage.text = "Filters cleared."
        refresh()
    }

    private fun selectedCategoryId(spinner: Spinner): Long? =
        categories.getOrNull(spinner.selectedItemPosition - 1)?.categoryId

    private fun refresh() {
        if (isDestroyed || isFinishing) return
        val filter = activeFilter
        worker.execute {
            try {
                val data = repository.load(filter)
                runOnUiThread { if (filter == activeFilter && !isDestroyed) render(data) }
            } catch (error: Exception) {
                runOnUiThread { filterMessage.text = "Could not load history: ${error.message}" }
            }
        }
    }

    private fun render(data: ScreenData) {
        val formCategoryId = selectedCategoryId(categorySpinner)
        categories = data.categories
        setSpinner(categorySpinner, "Choose category", formCategoryId)
        setSpinner(filterCategorySpinner, "All categories", activeFilter.categoryId)
        val dollars = data.visibleTotalCents.toBigDecimal(2).toPlainString()
        totalText.text = "Total of visible expenses: \$$dollars"

        historyList.removeAllViews()
        emptyText.visibility = if (data.expenses.isEmpty()) View.VISIBLE else View.GONE
        data.expenses.forEach { historyList.addView(expenseCard(it)) }
    }

    private fun setSpinner(spinner: Spinner, placeholder: String, selectedId: Long?) {
        val labels = listOf(placeholder) + categories.map { it.categoryName }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(1 + categories.indexOfFirst { it.categoryId == selectedId })
    }

    private fun expenseCard(row: HistoryRow): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(203, 213, 225))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(8) }
        }
        card.addView(text("${money(row.amountCents)}  •  ${row.description ?: "Expense"}", 18f, true))
        card.addView(text("${row.expenseDate}  |  ${row.categoryName}  |  ${row.merchantName ?: "No merchant"}", 14f))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Edit"
            setAllCaps(false)
            minHeight = dp(48)
            setOnClickListener { beginEdit(row) }
        })
        actions.addView(Button(this).apply {
            text = "Delete"
            setAllCaps(false)
            minHeight = dp(48)
            setOnClickListener { confirmDelete(row) }
        })
        card.addView(actions)
        return card
    }

    private fun text(value: String, size: Float, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = value
        textSize = size
        setTextColor(Color.rgb(30, 41, 59))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun beginEdit(row: HistoryRow) {
        editingExpenseId = row.expenseId
        formTitle.text = "Edit expense"
        saveExpenseButton.text = "Update expense"
        cancelEditButton.visibility = View.VISIBLE
        amountInput.setText("${row.amountCents / 100}.${(row.amountCents % 100).toString().padStart(2, '0')}")
        dateInput.setText(row.expenseDate)
        merchantInput.setText(row.merchantName ?: "")
        descriptionInput.setText(row.description ?: "")
        setSpinner(categorySpinner, "Choose category", row.categoryId)
        formMessage.text = "Editing expense #${row.expenseId}."
        mainScroll.post { mainScroll.smoothScrollTo(0, expenseFormSection.top) }
    }

    private fun clearExpenseForm() {
        editingExpenseId = null
        formTitle.text = "Add expense"
        saveExpenseButton.text = "Save expense"
        cancelEditButton.visibility = View.GONE
        amountInput.text.clear()
        dateInput.text.clear()
        merchantInput.text.clear()
        descriptionInput.text.clear()
        categorySpinner.setSelection(0)
        formMessage.text = ""
    }

    private fun confirmDelete(row: HistoryRow) {
        AlertDialog.Builder(this)
            .setTitle("Delete expense?")
            .setMessage("Delete ${row.description ?: "this expense"} (${money(row.amountCents)})?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                worker.execute {
                    try {
                        repository.deleteExpense(row.expenseId)
                        runOnUiThread { formMessage.text = "Expense deleted." }
                        runOnUiThread { refresh() }
                    } catch (error: Exception) {
                        runOnUiThread { formMessage.text = error.message ?: "Could not delete expense." }
                    }
                }
            }
            .show()
    }

    override fun onDestroy() {
        worker.execute { database.close() }
        worker.shutdown()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun money(cents: Long): String =
        "\$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}

