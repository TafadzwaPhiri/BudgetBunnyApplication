package com.vcsd.budgetbunnypoe

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.data.PieEntry
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class CategoryData(
    var id: String = "",
    val name: String = "",
    var expenseSum: Int = 0
)

class Category : AppCompatActivity() {

    private lateinit var categoriesRecyclerView: RecyclerView
    private lateinit var categoryAdapter: CategoryAdapter
    private lateinit var categories: MutableList<CategoryData>
    private lateinit var totalAllCategoriesTextView: TextView
    private lateinit var database: FirebaseDatabase
    private lateinit var userId: String
    private lateinit var btnThisMonth: Button
    private lateinit var customDateLayout: LinearLayout
    private lateinit var btnStartDate: Button
    private lateinit var btnEndDate: Button
    private var selectedStartDate: String? = null
    private var selectedEndDate: String? = null
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)

        enableEdgeToEdge()
        setContentView(R.layout.activity_category)

        val addCategoryButton: Button = findViewById(R.id.addCategoryButton)
        addCategoryButton.setOnClickListener {
            val intent = Intent(this, AddCategory::class.java)
            startActivity(intent)
        }
        totalAllCategoriesTextView = findViewById(R.id.totalAllCategories)
        categoriesRecyclerView = findViewById(R.id.categoryRecyclerView)
        categoriesRecyclerView.layoutManager = LinearLayoutManager(this)
        categories = mutableListOf()
        categoryAdapter = CategoryAdapter(categories)
        categoriesRecyclerView.adapter = categoryAdapter

        btnThisMonth = findViewById(R.id.btndateCategory)
        customDateLayout = findViewById(R.id.customDateLayoutCategory)
        btnStartDate = findViewById(R.id.btnStartDateCategory)
        btnEndDate = findViewById(R.id.btnEndDateCategory)

        btnThisMonth.setOnClickListener {
            filterExpensesByMonth()
        }

        btnStartDate.setOnClickListener {
            showDatePickerDialog(true)
        }

        btnEndDate.setOnClickListener {
            showDatePickerDialog(false)
        }

        // Initially hide custom date range
        customDateLayout.visibility = View.GONE

        // Show custom date range on long click of the calendar button
        btnThisMonth.setOnLongClickListener {
            customDateLayout.visibility = View.VISIBLE
            true // Consume the long click
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            userId = user.uid
            database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app")
            fetchCategoriesAndExpenses(null, null) // Initial fetch without date filter
        } else {
            Log.e("FirebaseAuth", "User is not logged in")
        }

        val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNavigation.setOnItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> {
                    if (this::class.java != Category::class.java) {
                        startActivity(Intent(this, Category::class.java))
                        overridePendingTransition(0, 0)
                    }
                    true
                }
                R.id.nav_expense -> {
                    if (javaClass != Expense::class.java) {
                        startActivity(Intent(this, Expense::class.java))
                        overridePendingTransition(0, 0)
                    }
                    true
                }
                R.id.nav_graph -> {
                    if (javaClass != Statistics::class.java) {
                        startActivity(Intent(this, Statistics::class.java))
                        overridePendingTransition(0, 0)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun showDatePickerDialog(isStartDate: Boolean) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val datePickerDialog = DatePickerDialog(
            this,
            { _, year, monthOfYear, dayOfMonth ->
                val selectedDate = "$year-${String.format("%02d", monthOfYear + 1)}-${String.format("%02d", dayOfMonth)}"
                if (isStartDate) {
                    selectedStartDate = selectedDate
                    btnStartDate.text = selectedDate
                } else {
                    selectedEndDate = selectedDate
                    btnEndDate.text = selectedDate
                }
                // Filter when both start and end dates are selected
                if (selectedStartDate != null && selectedEndDate != null) {
                    fetchCategoriesAndExpenses(selectedStartDate!!, selectedEndDate!!)
                }
            },
            year,
            month,
            day
        )
        datePickerDialog.show()
    }

    private fun filterExpensesByMonth() {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val firstDayOfMonth = dateFormatter.format(Calendar.getInstance().apply {
            set(year, month, 1)
        }.time)
        val lastDayOfMonth = dateFormatter.format(Calendar.getInstance().apply {
            set(year, month, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        }.time)

        fetchCategoriesAndExpenses(firstDayOfMonth, lastDayOfMonth)
        // Optionally reset custom date selection
        selectedStartDate = null
        selectedEndDate = null
        btnStartDate.text = "Start Date"
        btnEndDate.text = "End Date"
        customDateLayout.visibility = View.GONE
    }

    private fun fetchCategoriesAndExpenses(startDate: String?, endDate: String?) {
        val categoriesRef = database.getReference("users").child(userId).child("categories")
        val expensesRef = database.getReference("users").child(userId).child("expenses")

        expensesRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(expensesSnapshot: DataSnapshot) {
                val categoryExpenseMap = mutableMapOf<String, Int>()
                for (expenseSnapshot in expensesSnapshot.children) {
                    val expenseDate = expenseSnapshot.child("date").getValue(String::class.java) ?: ""
                    val expenseAmount = expenseSnapshot.child("amount").getValue(String::class.java)?.toIntOrNull() ?: 0
                    val categoryId = expenseSnapshot.child("categoryId").getValue(String::class.java)

                    val isWithinRange = if (startDate != null && endDate != null) {
                        expenseDate >= startDate && expenseDate <= endDate
                    } else {
                        true
                    }

                    if (isWithinRange) {
                        categoryId?.let {
                            categoryExpenseMap[it] = (categoryExpenseMap[it] ?: 0) + expenseAmount
                        }
                    }
                }
                fetchCategories(categoryExpenseMap)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read expenses data", error.toException())
            }
        })
    }

    private fun fetchCategories(categoryExpenseMap: Map<String, Int>) {
        val categoriesRef = database.getReference("users").child(userId).child("categories")
        val entries = mutableListOf<PieEntry>()

        categoriesRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                categories.clear()
                var totalFilteredExpense = 0

                for (categorySnapshot in snapshot.children) {
                    val categoryId = categorySnapshot.key
                    val category = categorySnapshot.getValue(CategoryData::class.java)
                    if (category != null && categoryId != null) {
                        category.id = categoryId
                        category.expenseSum = categoryExpenseMap[categoryId] ?: 0
                        categories.add(category)
                        totalFilteredExpense += category.expenseSum

                        if (category.expenseSum > 0) {
                            entries.add(PieEntry(category.expenseSum.toFloat(), category.name))
                        }
                    }
                }

                totalAllCategoriesTextView.text = "R$totalFilteredExpense"
                categoryAdapter.notifyDataSetChanged()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read categories data", error.toException())
            }
        })
    }
}

class CategoryAdapter(private val categories: List<CategoryData>) :
    RecyclerView.Adapter<CategoryAdapter.CategoryViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CategoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.category_card_layout, parent, false)
        return CategoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: CategoryViewHolder, position: Int) {
        val category = categories[position]
        holder.nameTextView.text = category.name
        holder.amountTextView.text = "R${category.expenseSum}"
    }

    override fun getItemCount(): Int = categories.size

    class CategoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nameTextView: TextView = view.findViewById(R.id.categoryName)
        val amountTextView: TextView = view.findViewById(R.id.categoryAmount)
    }
}

