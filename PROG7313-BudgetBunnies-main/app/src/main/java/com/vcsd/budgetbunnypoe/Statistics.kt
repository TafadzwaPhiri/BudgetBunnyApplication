package com.vcsd.budgetbunnypoe

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.mikephil.charting.animation.Easing
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.github.mikephil.charting.utils.MPPointF
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import android.graphics.Typeface
import android.widget.Button
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class Statistics : AppCompatActivity() {

    private lateinit var pieChart: PieChart
    private lateinit var database: DatabaseReference
    private lateinit var userId: String
    private lateinit var totalSpentTextView: TextView
    private lateinit var totalLeftTextView: TextView
    private lateinit var toolbar: Toolbar
    private lateinit var categoryTableLayout: TableLayout
    private lateinit var monthSelectorText: TextView
    private lateinit var customDateLayout: LinearLayout
    private lateinit var btnStartDate: Button
    private lateinit var btnEndDate: Button

    private var selectedStartDate: String? = null
    private var selectedEndDate: String? = null
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val monthYearFormatter = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    private val calendar = Calendar.getInstance()
    private var currentMonth = calendar.get(Calendar.MONTH)
    private var currentYear = calendar.get(Calendar.YEAR)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_statistics)

        pieChart = findViewById(R.id.pieChart)
        toolbar = findViewById(R.id.toolbar)
        categoryTableLayout = findViewById(R.id.categoryTableLayout)
        monthSelectorText = findViewById(R.id.monthSelector)

        customDateLayout = findViewById(R.id.customDateLayout)
        btnStartDate = findViewById(R.id.btnStartDate)
        btnEndDate = findViewById(R.id.btnEndDate)

        try {
            totalSpentTextView = findViewById(R.id.totalSpent)
        } catch (e: Exception) {
            Log.e("Statistics", "totalSpent TextView not found", e)
        }

        try {
            totalLeftTextView = findViewById(R.id.totalLeft)
        } catch (e: Exception) {
            Log.e("Statistics", "totalLeft TextView not found", e)
        }

        toolbar.setNavigationOnClickListener {
            finish()
        }

        updateMonthYearDisplay()

        val prevMonthButton = findViewById<View>(R.id.btnPrevMonth)
        prevMonthButton.setOnClickListener {
            navigateMonth(-1)
            monthSelectorText.announceForAccessibility("Changed to ${monthSelectorText.text}")
        }

        val nextMonthButton = findViewById<View>(R.id.btnNextMonth)
        nextMonthButton.setOnClickListener {
            navigateMonth(1)
            monthSelectorText.announceForAccessibility("Changed to ${monthSelectorText.text}")
        }

        monthSelectorText.setOnLongClickListener {
            toggleCustomDateVisibility()
            if (customDateLayout.visibility == View.VISIBLE) {
                monthSelectorText.announceForAccessibility("Custom date range opened")
            } else {
                monthSelectorText.announceForAccessibility("Custom date range closed")
            }
            true
        }

        btnStartDate.setOnClickListener {
            showDatePickerDialog(true)
        }

        btnEndDate.setOnClickListener {
            showDatePickerDialog(false)
        }

        customDateLayout.visibility = View.GONE

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            userId = user.uid

            database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app")
                .getReference("users").child(userId)

            setupEmptyPieChart()

            loadDataForCurrentMonth()
        } else {
            Log.e("Statistics", "User is not logged in")
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun toggleCustomDateVisibility() {
        if (customDateLayout.visibility == View.VISIBLE) {
            customDateLayout.visibility = View.GONE
        } else {
            customDateLayout.visibility = View.VISIBLE
        }
    }

    private fun updateMonthYearDisplay() {
        calendar.set(Calendar.YEAR, currentYear)
        calendar.set(Calendar.MONTH, currentMonth)
        monthSelectorText.text = monthYearFormatter.format(calendar.time)
    }

    private fun navigateMonth(offset: Int) {
        calendar.set(Calendar.YEAR, currentYear)
        calendar.set(Calendar.MONTH, currentMonth)
        calendar.add(Calendar.MONTH, offset)

        currentMonth = calendar.get(Calendar.MONTH)
        currentYear = calendar.get(Calendar.YEAR)

        updateMonthYearDisplay()
        loadDataForCurrentMonth()
    }

    private fun loadDataForCurrentMonth() {
        // Reset custom date selection
        selectedStartDate = null
        selectedEndDate = null
        btnStartDate.text = "Start Date"
        btnEndDate.text = "End Date"

        clearPieChart("Loading...")
        categoryTableLayout.removeAllViews()

        calendar.set(Calendar.YEAR, currentYear)
        calendar.set(Calendar.MONTH, currentMonth)
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        val firstDayOfMonth = dateFormatter.format(calendar.time)

        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        val lastDayOfMonth = dateFormatter.format(calendar.time)

        fetchCategoryExpensesAndDisplay(firstDayOfMonth, lastDayOfMonth)
    }

    private fun showDatePickerDialog(isStartDate: Boolean) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val datePickerDialog = DatePickerDialog(
            this,
            { _, selectedYear, monthOfYear, dayOfMonth ->
                val selectedDate = "$selectedYear-${String.format("%02d", monthOfYear + 1)}-${String.format("%02d", dayOfMonth)}"
                if (isStartDate) {
                    selectedStartDate = selectedDate
                    btnStartDate.text = selectedDate
                    btnStartDate.announceForAccessibility("Start date set to $selectedDate")
                } else {
                    selectedEndDate = selectedDate
                    btnEndDate.text = selectedDate
                    btnEndDate.announceForAccessibility("End date set to $selectedDate")
                }

                if (selectedStartDate != null && selectedEndDate != null) {
                    fetchCategoryExpensesAndDisplay(selectedStartDate!!, selectedEndDate!!)
                    val announcement = "Showing data from $selectedStartDate to $selectedEndDate"
                    totalSpentTextView.announceForAccessibility(announcement)
                }
            },
            year,
            month,
            day
        )

        datePickerDialog.setTitle(if (isStartDate) "Select Start Date" else "Select End Date")
        datePickerDialog.show()
    }

    private fun setupEmptyPieChart() {

        // https://www.geeksforgeeks.org/android-create-a-pie-chart-with-kotlin/

        pieChart.description.isEnabled = false
        pieChart.isDrawHoleEnabled = true
        pieChart.setHoleColor(Color.parseColor("#1F2937"))
        pieChart.setTransparentCircleColor(Color.WHITE)
        pieChart.setTransparentCircleAlpha(110)
        pieChart.holeRadius = 58f
        pieChart.transparentCircleRadius = 61f
        pieChart.setDrawCenterText(true)
        pieChart.rotationAngle = 0f
        pieChart.isRotationEnabled = true
        pieChart.isHighlightPerTapEnabled = true
        pieChart.centerText = "Loading..."
        pieChart.setCenterTextTypeface(Typeface.DEFAULT_BOLD)
        pieChart.setCenterTextColor(Color.parseColor("#02f5d5"))
        pieChart.setCenterTextSize(16f)

        val legend = pieChart.legend
        legend.verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
        legend.horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
        legend.orientation = Legend.LegendOrientation.HORIZONTAL
        legend.setDrawInside(false)
        legend.textColor = Color.WHITE
        legend.textSize = 12f
        legend.typeface = Typeface.DEFAULT_BOLD
        legend.isWordWrapEnabled = true
    }

    private fun fetchCategoryExpensesAndDisplay(startDate: String? = null, endDate: String? = null) {
        // pieChart.centerText = "Loading..."
        pieChart.invalidate()
        categoryTableLayout.removeAllViews()

        database.child("categories").addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(categoriesSnapshot: DataSnapshot) {
                if (!categoriesSnapshot.exists()) {
                    Log.d("Statistics", "No categories found")
                    pieChart.centerText = "No categories found"
                    pieChart.invalidate()
                    return
                }

                database.child("expenses").addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(expensesSnapshot: DataSnapshot) {
                        if (!expensesSnapshot.exists()) {
                            Log.d("Statistics", "No expenses found")
                            pieChart.centerText = "No expenses found"
                            pieChart.invalidate()
                            return
                        }

                        val categoryExpenseMap = mutableMapOf<String, Float>()
                        var totalExpenses = 0f

                        var totalMaxBudget = 0.0
                        val relevantCategoryIds = mutableSetOf<String>()

                        for (expenseSnapshot in expensesSnapshot.children) {
                            val categoryId = expenseSnapshot.child("categoryId").getValue(String::class.java)
                            val expenseDate = expenseSnapshot.child("date").getValue(String::class.java) ?: ""

                            val isWithinDateRange = if (startDate != null && endDate != null) {
                                expenseDate >= startDate && expenseDate <= endDate
                            } else {
                                true
                            }

                            if (isWithinDateRange && categoryId != null) {
                                relevantCategoryIds.add(categoryId)
                            }
                        }

                        if (relevantCategoryIds.isEmpty()) {
                            for (categorySnapshot in categoriesSnapshot.children) {
                                val maxGoal = categorySnapshot.child("maxAmount").getValue(Double::class.java) ?: 0.0
                                totalMaxBudget += maxGoal
                            }
                        } else {
                            for (categoryId in relevantCategoryIds) {
                                val categorySnapshot = categoriesSnapshot.child(categoryId)
                                if (categorySnapshot.exists()) {
                                    val maxGoal = categorySnapshot.child("maxAmount").getValue(Double::class.java) ?: 0.0
                                    totalMaxBudget += maxGoal
                                }
                            }
                        }

                        for (expenseSnapshot in expensesSnapshot.children) {
                            val categoryId = expenseSnapshot.child("categoryId").getValue(String::class.java)
                            val amountStr = expenseSnapshot.child("amount").getValue(String::class.java)
                            val expenseDate = expenseSnapshot.child("date").getValue(String::class.java) ?: ""

                            val isWithinDateRange = if (startDate != null && endDate != null) {
                                expenseDate >= startDate && expenseDate <= endDate
                            } else {
                                true
                            }

                            if (isWithinDateRange && categoryId != null && amountStr != null) {
                                try {
                                    val amount = amountStr.toFloat()
                                    categoryExpenseMap[categoryId] = (categoryExpenseMap[categoryId] ?: 0f) + amount
                                    totalExpenses += amount
                                } catch (e: NumberFormatException) {
                                    Log.e("Statistics", "Error parsing amount: $amountStr", e)
                                }
                            }
                        }

                        val totalLeft = totalMaxBudget - totalExpenses

                        if (categoryExpenseMap.isNotEmpty()) {
                            val entries = mutableListOf<PieEntry>()
                            val categoryBudgetInfoList = mutableListOf<CategoryBudgetInfo>()

                            for ((categoryId, totalAmount) in categoryExpenseMap) {
                                val categorySnapshot = categoriesSnapshot.child(categoryId)
                                val categoryName = categorySnapshot.child("name").getValue(String::class.java) ?: "Unknown"
                                val minGoal = categorySnapshot.child("minAmount").getValue(Double::class.java) ?: 0.0
                                val maxGoal = categorySnapshot.child("maxAmount").getValue(Double::class.java) ?: 0.0

                                val isOverBudget = totalAmount > maxGoal.toFloat()

                                if (totalAmount > 0f) {
                                    entries.add(PieEntry(totalAmount, categoryName))
                                    Log.d("Statistics", "Adding entry: $categoryName = $totalAmount, min: $minGoal, max: $maxGoal")

                                    categoryBudgetInfoList.add(
                                        CategoryBudgetInfo(
                                            name = categoryName,
                                            amount = totalAmount,
                                            minGoal = minGoal,
                                            maxGoal = maxGoal,
                                            isOverBudget = isOverBudget
                                        )
                                    )
                                }
                            }

                            if (entries.isNotEmpty()) {
                                try {
                                    if (::totalSpentTextView.isInitialized) {
                                        totalSpentTextView.text = "R${totalExpenses.toInt()}"
                                    }

                                    if (::totalLeftTextView.isInitialized) {
                                        totalLeftTextView.text = "R${totalLeft.toInt()}"
                                    }
                                } catch (e: Exception) {
                                    Log.e("Statistics", "Error updating totals", e)
                                }

                                setupPieChart(entries)
                                createCategoryBudgetTable(categoryBudgetInfoList)
                            } else {
                                clearPieChart("No expenses recorded for this month")
                                categoryTableLayout.removeAllViews()

                                if (::totalSpentTextView.isInitialized) {
                                    totalSpentTextView.text = "0"
                                }
                                if (::totalLeftTextView.isInitialized) {
                                    totalLeftTextView.text = "0"
                                }
                            }
                        } else {
                            clearPieChart("No expenses recorded for this month")
                            categoryTableLayout.removeAllViews()

                            // Update totals to zero
                            if (::totalSpentTextView.isInitialized) {
                                totalSpentTextView.text = "0"
                            }
                            if (::totalLeftTextView.isInitialized) {
                                totalLeftTextView.text = "0"
                            }
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.e("Statistics", "Error fetching expenses: ${error.message}")
                        pieChart.centerText = "Error loading data"
                        pieChart.invalidate()
                    }
                })
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Statistics", "Error fetching categories: ${error.message}")
                pieChart.centerText = "Error loading data"
                pieChart.invalidate()
            }
        })
    }

    private fun setupPieChart(entries: List<PieEntry>) {
        Log.d("Statistics", "Setting up pie chart with ${entries.size} entries")

        val dataSet = PieDataSet(entries, "Category Expenses")
        dataSet.setDrawIcons(false)
        dataSet.sliceSpace = 3f
        dataSet.iconsOffset = MPPointF(0f, 40f)
        dataSet.selectionShift = 5f

        val colors = listOf(
            Color.parseColor("#FFA726"),
            Color.parseColor("#66BB6A"),
            Color.parseColor("#29B6F6"),
            Color.parseColor("#EF5350"),
            Color.parseColor("#AB47BC"),
            Color.parseColor("#FFC107"),
            Color.parseColor("#5C6BC0"),
            Color.parseColor("#26A69A")
        )
        dataSet.colors = colors

        val data = PieData(dataSet)
        data.setValueFormatter(PercentFormatter(pieChart))
        data.setValueTextSize(14f)
        data.setValueTextColor(Color.WHITE)

        pieChart.data = data
        pieChart.highlightValues(null)
        pieChart.centerText = "Hop Through Your Spending"

        pieChart.animateY(1400, Easing.EaseInOutQuad)

        pieChart.invalidate()
    }

    private fun createCategoryBudgetTable(categoryList: List<CategoryBudgetInfo>) {
        categoryTableLayout.removeAllViews()

        val headerRow = TableRow(this)
        headerRow.layoutParams = TableRow.LayoutParams(
            TableRow.LayoutParams.MATCH_PARENT,
            TableRow.LayoutParams.WRAP_CONTENT
        )

        val headers = listOf("Category", "Amount", "Min Goal", "Max Goal", "Status")
        headers.forEach { headerText ->
            val headerView = createTableHeaderCell(headerText)
            headerRow.addView(headerView)
        }

        categoryTableLayout.addView(headerRow)

        addTableDivider()

        categoryList.forEach { category ->
            val dataRow = TableRow(this)
            dataRow.layoutParams = TableRow.LayoutParams(
                TableRow.LayoutParams.MATCH_PARENT,
                TableRow.LayoutParams.WRAP_CONTENT
            )

            dataRow.addView(createTableCell(category.name))
            dataRow.addView(createTableCell("R${category.amount.toInt()}"))
            dataRow.addView(createTableCell("R${category.minGoal.toInt()}"))
            dataRow.addView(createTableCell("R${category.maxGoal.toInt()}"))

            val statusText = if (category.isOverBudget) "Over Budget" else "Within Budget"
            val statusCell = createStatusCell(statusText, category.isOverBudget)
            dataRow.addView(statusCell)

            categoryTableLayout.addView(dataRow)

            if (categoryList.indexOf(category) < categoryList.size - 1) {
                addTableDivider()
            }
        }
    }

    private fun addTableDivider() {
        val dividerRow = TableRow(this)
        dividerRow.layoutParams = TableRow.LayoutParams(
            TableRow.LayoutParams.MATCH_PARENT,
            TableRow.LayoutParams.WRAP_CONTENT
        )

        val dividerView = View(this)
        val params = TableRow.LayoutParams(
            TableRow.LayoutParams.MATCH_PARENT,
            1
        )
        params.span = 5
        params.setMargins(0, 8, 0, 8)
        dividerView.layoutParams = params
        dividerView.setBackgroundColor(Color.parseColor("#3D4A5C"))

        dividerRow.addView(dividerView)
        categoryTableLayout.addView(dividerRow)
    }

    private fun createTableHeaderCell(text: String): TextView {
        val textView = TextView(this)
        textView.text = text
        textView.setPadding(16, 16, 16, 16)
        textView.setTextColor(Color.parseColor("#E5E7EB"))
        textView.textSize = 16f
        textView.setTypeface(null, Typeface.BOLD)

        val layoutParams = TableRow.LayoutParams(
            TableRow.LayoutParams.WRAP_CONTENT,
            TableRow.LayoutParams.WRAP_CONTENT
        )
        layoutParams.weight = 1f
        textView.layoutParams = layoutParams

        return textView
    }

    private fun createTableCell(text: String): TextView {
        val textView = TextView(this)
        textView.text = text
        textView.setPadding(16, 16, 16, 16)
        textView.setTextColor(Color.parseColor("#D1D5DB"))

        val layoutParams = TableRow.LayoutParams(
            TableRow.LayoutParams.WRAP_CONTENT,
            TableRow.LayoutParams.WRAP_CONTENT
        )
        layoutParams.weight = 1f
        textView.layoutParams = layoutParams

        return textView
    }

    private fun createStatusCell(text: String, isOverBudget: Boolean): TextView {
        val textView = TextView(this)
        textView.text = text
        textView.setPadding(16, 8, 16, 8)

        val backgroundColor = if (isOverBudget) {
            Color.parseColor("#EF4444")
        } else {
            Color.parseColor("#10B981")
        }

        textView.setTextColor(Color.WHITE)

        val backgroundDrawable = ContextCompat.getDrawable(this, R.drawable.rounded_status_background)
        backgroundDrawable?.setTint(backgroundColor)
        textView.background = backgroundDrawable

        val layoutParams = TableRow.LayoutParams(
            TableRow.LayoutParams.WRAP_CONTENT,
            TableRow.LayoutParams.WRAP_CONTENT
        )
        layoutParams.weight = 1f
        textView.layoutParams = layoutParams

        return textView
    }

    private fun clearPieChart(message: String) {
        pieChart.data = null
        pieChart.clear()
        pieChart.centerText = message
        pieChart.invalidate()
    }
}
