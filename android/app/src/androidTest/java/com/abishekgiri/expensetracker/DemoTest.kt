package com.abishekgiri.expensetracker

import android.os.SystemClock
import android.graphics.Rect
import android.view.View
import android.widget.ScrollView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import android.widget.Button
import android.widget.LinearLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import org.hamcrest.Matchers.*
import org.junit.Assert.assertEquals
import org.junit.Test

/** Run on a fresh demo installation. Force-stop and reopen the app between the two tests. */
class DemoTest {
    // Center controls in the long form so taps stay clear of system bars.
    private fun centerInForm() = object : ViewAction {
        override fun getDescription() = "center the control in the expense form"
        override fun getConstraints() = isDescendantOfA(withId(R.id.mainScroll))
        override fun perform(controller: UiController, view: View) {
            val scroll = view.rootView.findViewById<ScrollView>(R.id.mainScroll)
            val bounds = Rect(0, 0, view.width, view.height)
            scroll.offsetDescendantRectToMyCoords(view, bounds)
            scroll.scrollTo(0, bounds.centerY() - scroll.height / 2)
            controller.loopMainThreadUntilIdle()
        }
    }

    private fun tap(id: Int) = onView(withId(id)).perform(centerInForm(), click())
    private fun enter(id: Int, value: String) {
        onView(withId(id)).perform(centerInForm(), replaceText(value))
    }
    private fun choose(id: Int, name: String) {
        tap(id)
        onData(equalTo(name)).perform(click())
    }
    private fun show(id: Int, value: String) {
        onView(withId(id)).perform(centerInForm()).check(matches(withText(value)))
        SystemClock.sleep(600)
    }
    private fun history(total: String, vararg descriptions: String) {
        show(R.id.totalText, "Total of visible expenses: \$$total")
        onView(withId(R.id.historyList)).check { v, _ ->
            val list = v as LinearLayout
            assertEquals(descriptions.size, list.childCount)
        }
        for (description in descriptions) {
            onView(withText(endsWith("•  $description"))).perform(centerInForm()).check(matches(isDisplayed()))
        }
    }
    private fun coffeeAction(label: String) {
        onView(allOf(isAssignableFrom(Button::class.java), withText(label),
            isDescendantOfA(withChild(withText(endsWith("•  Coffee"))))))
            .perform(centerInForm(), click())
    }
    private fun addExpense(amount: String, date: String, category: String, merchant: String, description: String) {
        enter(R.id.amountInput, amount)
        enter(R.id.dateInput, date)
        choose(R.id.categorySpinner, category)
        enter(R.id.merchantInput, merchant)
        enter(R.id.descriptionInput, description)
        tap(R.id.saveExpenseButton)
        show(R.id.formMessage, "Expense saved.")
    }

    @Test fun t1ThroughT7() {
        ActivityScenario.launch(MainActivity::class.java).use {
            history("0.00")
            for (name in listOf("Food", "Transport", "Food")) {
                enter(R.id.newCategoryName, name)
                tap(R.id.addCategoryButton)
                SystemClock.sleep(300)
            }
            show(R.id.categoryMessage, "That category already exists.")
            addExpense("12.50", "2026-09-18", "Food", "Corner Cafe", "Coffee")
            history("12.50", "Coffee")
            addExpense("2.50", "2026-09-20", "Transport", "", "Bus fare")
            history("15.00", "Coffee", "Bus fare")
            onView(withText(containsString("Transport  |  No merchant"))).perform(centerInForm())

            for (amount in listOf("", "abc", "0", "-1", "1.234")) {
                enter(R.id.amountInput, amount)
                tap(R.id.saveExpenseButton)
                val message = when (amount) {
                    "" -> "Enter an amount."
                    "abc" -> "Enter a number such as 12.50."
                    "1.234" -> "Use no more than two decimal places."
                    else -> "Amount must be greater than zero."
                }
                show(R.id.formMessage, message)
                history("15.00", "Coffee", "Bus fare")
            }
            enter(R.id.amountInput, "1.00")
            enter(R.id.dateInput, "2026-09-18")
            tap(R.id.saveExpenseButton)
            show(R.id.formMessage, "Choose a category.")
            choose(R.id.categorySpinner, "Food")
            enter(R.id.dateInput, "2026-02-30")
            tap(R.id.saveExpenseButton)
            show(R.id.formMessage, "Enter a real calendar date.")
            history("15.00", "Coffee", "Bus fare")

            coffeeAction("Edit")
            show(R.id.formTitle, "Edit expense")
            enter(R.id.amountInput, "10.00")
            tap(R.id.saveExpenseButton)
            show(R.id.formMessage, "Expense updated.")
            history("12.50", "Coffee", "Bus fare")
            choose(R.id.filterCategorySpinner, "Food")
            tap(R.id.applyFiltersButton)
            history("10.00", "Coffee")
            tap(R.id.clearFiltersButton)
            enter(R.id.startDateInput, "2026-09-20")
            enter(R.id.endDateInput, "2026-09-20")
            tap(R.id.applyFiltersButton)
            history("2.50", "Bus fare")
            choose(R.id.filterCategorySpinner, "Food")
            tap(R.id.applyFiltersButton)
            history("0.00")
            tap(R.id.clearFiltersButton)
            history("12.50", "Coffee", "Bus fare")
            enter(R.id.startDateInput, "2026-09-21")
            enter(R.id.endDateInput, "2026-09-20")
            tap(R.id.applyFiltersButton)
            show(R.id.filterMessage, "End date must be on or after start date.")
        }
    }

    @Test fun t8ThenT9AfterRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            history("12.50", "Coffee", "Bus fare")
            coffeeAction("Delete")
            onView(withId(android.R.id.button1)).perform(click())
            history("2.50", "Bus fare")
        }
    }
}
