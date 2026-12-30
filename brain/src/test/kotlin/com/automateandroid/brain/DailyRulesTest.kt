package com.automateandroid.brain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyRulesTest {
    private fun check(wanted: Command?, vararg said: String) = said.forEach { assertEquals(it, wanted, PhoneRules.understand(it)) }

    @Test fun `adding to a list`() {
        check(AddToList(ListName.Shopping, listOf("milk")), "add milk to my shopping list", "Jarvis, put milk on the grocery list please", "add milk to the list")
        check(AddToList(ListName.Shopping, listOf("milk", "eggs", "brown bread")), "add milk, eggs and brown bread to my shopping list", "add to my shopping list: milk, eggs, and brown bread")
        check(AddToList(ListName.ToDo, listOf("call Ravi and pay the rent")), "add call Ravi and pay the rent to my to-do list", "add call Ravi and pay the rent to my to do list")
        check(null, "add Ravi to the guest list")
    }

    @Test fun `seeing and clearing a list`() {
        check(ShowList(ListName.Shopping), "what's on my shopping list?", "show my shopping list", "shopping list", "read out my shopping list", "what do I need to buy")
        check(ShowList(ListName.ToDo), "what's on my to-do list", "open my todo list", "my to do list")
        check(TakeOffList(ListName.Shopping, "milk"), "remove milk from my shopping list", "take milk off my shopping list", "tick off milk on my shopping list", "cross milk off the list")
        check(ClearList(ListName.Shopping), "clear my shopping list", "delete everything from my shopping list")
        check(ClearList(ListName.ToDo), "empty my to-do list")
    }

    @Test fun `money that was spent`() {
        check(Spend(25_000, "petrol"), "I spent 250 on petrol", "spent ₹250 on petrol", "paid Rs. 250 for petrol", "I spent 250 rupees on petrol today", "add expense 250 petrol", "add expense petrol 250", "log 250 for petrol", "add 250 to my expenses for petrol", "I bought petrol for 250 rupees", "I spent two hundred and fifty rupees on petrol")
        check(Spend(125_050, "groceries", daysAgo = 1), "I spent 1,250.50 on groceries yesterday", "yesterday I spent 1250.50 on groceries")
        check(Spend(200_000, "shoes"), "spent 2 thousand on shoes", "spent 2k on shoes", "spent two thousand on shoes")
        check(Spend(15_000_000, "a scooter"), "spent 1.5 lakh on a scooter", "I spent one lakh fifty thousand on a scooter")
        check(Spend(10_000, "tea"), "spent a hundred on tea")
        check(Spend(50_000, ""), "I spent 500")
        check(null, "I spent 2 hours on the phone", "spent 0 on tea")
    }

    @Test fun `questions about spending`() {
        check(ShowSpending(Period.ThisMonth), "how much did I spend this month?", "how much have I spent", "show my expenses", "what are my expenses for this month", "expenses")
        check(ShowSpending(Period.Today), "what did I spend today", "how much did I spend today")
        check(ShowSpending(Period.LastWeek, "petrol"), "how much did I spend on petrol last week", "expenses for petrol in last week")
        check(ShowSpending(Period.ThisMonth, "petrol"), "how much did I spend on petrol")
    }

    @Test fun `periods`() {
        val day = LocalDate.of(2026, 12, 30)
        assertEquals(LocalDate.of(2026, 12, 28)..LocalDate.of(2027, 1, 3), Period.ThisWeek.days(day))
        assertEquals(LocalDate.of(2026, 11, 1)..LocalDate.of(2026, 11, 30), Period.LastMonth.days(day))
        assertEquals(LocalDate.of(2025, 1, 1)..LocalDate.of(2025, 12, 31), Period.LastYear.days(day))
    }

    @Test fun `missed calls`() {
        check(CallBack, "call back my last missed call", "call back", "return my missed call", "call my last missed call", "call the last missed call back")
        check(ShowMissedCalls, "show my missed calls", "missed calls", "do I have any missed calls?", "who called me", "did I miss any calls")
        check(Call("Ravi"), "call back Ravi", "call Ravi")
    }
}
