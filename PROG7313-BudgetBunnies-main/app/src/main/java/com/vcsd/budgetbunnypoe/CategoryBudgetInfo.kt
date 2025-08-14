package com.vcsd.budgetbunnypoe

data class CategoryBudgetInfo(
    val name: String,
    val amount: Float,
    val minGoal: Double,
    val maxGoal: Double,
    val isOverBudget: Boolean
)
