package com.abishekgiri.expensetracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InputValidatorTest {
    @Test fun T2_and_T3_convertDollarsToWholeCents() {
        assertEquals(1250L, InputValidator.amountCents("12.50"))
        assertEquals(250L, InputValidator.amountCents("2.50"))
        assertEquals(1000L, InputValidator.amountCents("10.00"))
    }

    @Test fun T4_rejectsEveryRequiredInvalidAmount() {
        listOf("", "abc", "0", "-1", "1.234").forEach { value ->
            assertThrows(InputProblem::class.java) { InputValidator.amountCents(value) }
        }
    }

    @Test fun T5_requiresCategoryAndRealIsoDate() {
        assertThrows(InputProblem::class.java) {
            InputValidator.expense("12.50", "2026-09-18", null, "", "Coffee")
        }
        assertThrows(InputProblem::class.java) { InputValidator.date("2026-02-30") }
        assertThrows(InputProblem::class.java) { InputValidator.date("09/18/2026") }
    }

    @Test fun T7_rejectsReversedDateRange() {
        assertThrows(InputProblem::class.java) {
            InputValidator.range("2026-09-21", "2026-09-20")
        }
    }

    @Test fun trimsOptionalFieldsWithoutChangingCents() {
        val input = InputValidator.expense(" 12.50 ", " 2026-09-18 ", 2, " Corner Cafe ", " Coffee ")
        assertEquals(1250L, input.amountCents)
        assertEquals("2026-09-18", input.expenseDate)
        assertEquals("Corner Cafe", input.merchantName)
        assertEquals("Coffee", input.description)
    }
}

