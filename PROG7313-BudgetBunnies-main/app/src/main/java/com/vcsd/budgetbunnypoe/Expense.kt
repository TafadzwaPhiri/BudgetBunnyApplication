package com.vcsd.budgetbunnypoe
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.util.Calendar
import java.util.Locale
import android.app.DatePickerDialog
import java.text.SimpleDateFormat

class Expense : AppCompatActivity() {

    private lateinit var expensesContainer: LinearLayout
    private lateinit var totalAllExpenses: TextView
    private lateinit var databaseRef: DatabaseReference
    private lateinit var auth: FirebaseAuth
    private lateinit var btnThisMonth: Button
    private lateinit var customDateLayout: LinearLayout
    private lateinit var btnStartDate: Button
    private lateinit var btnEndDate: Button
    private var selectedStartDate: String? = null
    private var selectedEndDate: String? = null
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private var currentUserId: String? = null // Add this line

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_expense)

        // Initialize Firebase with specific database region URL
        auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser
        val database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app")
        databaseRef = database.reference

        // Get current user ID
        currentUserId = currentUser?.uid // Assign the UID to the class-level variable

        expensesContainer = findViewById(R.id.expensesContainer)
        totalAllExpenses = findViewById(R.id.totalAllExpenses)
        val addExpenseButton: Button = findViewById(R.id.addExpenseButton)
        btnThisMonth = findViewById(R.id.btndate)
        customDateLayout = findViewById(R.id.customDateLayout)
        btnStartDate = findViewById(R.id.btnStartDate)
        btnEndDate = findViewById(R.id.btnEndDate)

        addExpenseButton.setOnClickListener {
            startActivity(Intent(this, AddExpense::class.java))
        }

        btnThisMonth.setOnClickListener {
            showDatePickerDialog(null) // Call showDatePickerDialog without specifying start or end
            // Optionally hide the custom date layout when the single calendar button is pressed
            customDateLayout.visibility = View.GONE
            selectedStartDate = null
            selectedEndDate = null
            btnStartDate.text = "Start Date"
            btnEndDate.text = "End Date"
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

        val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNavigation.setOnItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> {
                    if (javaClass != Category::class.java) {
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
                else -> false
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Fetch initial expenses
        currentUserId?.let { uid -> // Use the class-level variable
            fetchExpenses(uid)
        }
    }

    private fun showDatePickerDialog(isStartDate: Boolean?) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val datePickerDialog = DatePickerDialog(
            this,
            { _, year, monthOfYear, dayOfMonth ->
                val selectedDate = "$year-${String.format("%02d", monthOfYear + 1)}-${String.format("%02d", dayOfMonth)}"
                if (isStartDate == null) {
                    // If called from the single calendar button, filter by the selected date
                    currentUserId?.let { uid ->
                        filterExpensesByDateRange(uid, selectedDate, selectedDate)
                    }
                } else if (isStartDate) {
                    selectedStartDate = selectedDate
                    btnStartDate.text = selectedDate
                    // Filter if end date is also selected
                    if (selectedEndDate != null) {
                        currentUserId?.let { uid ->
                            filterExpensesByDateRange(uid, selectedStartDate!!, selectedEndDate!!)
                        }
                    }
                } else {
                    selectedEndDate = selectedDate
                    btnEndDate.text = selectedDate
                    // Filter if start date is also selected
                    if (selectedStartDate != null) {
                        currentUserId?.let { uid ->
                            filterExpensesByDateRange(uid, selectedStartDate!!, selectedEndDate!!)
                        }
                    }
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

        currentUserId?.let { uid -> // Use the class-level variable
            filterExpensesByDateRange(uid, firstDayOfMonth, lastDayOfMonth)
            // Optionally reset custom date selection
            selectedStartDate = null
            selectedEndDate = null
            btnStartDate.text = "Start Date"
            btnEndDate.text = "End Date"
            customDateLayout.visibility = View.GONE
        }
    }

    private fun filterExpensesByDateRange(uid: String, startDate: String, endDate: String) {
        val expensesRef = databaseRef.child("users").child(uid).child("expenses")
        val categoriesRef = databaseRef.child("users").child(uid).child("categories")

        expensesRef.orderByChild("date")
            .startAt(startDate)
            .endAt(endDate + "\uf8ff") // Add a Unicode character to include the end date
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(expenseSnapshot: DataSnapshot) {
                    var totalAmount = 0
                    expensesContainer.removeAllViews()

                    for (expense in expenseSnapshot.children) {
                        val title = expense.child("title").value?.toString() ?: ""
                        val description = expense.child("description").value?.toString() ?: ""
                        val amount = expense.child("amount").value?.toString()?.toIntOrNull() ?: 0
                        val date = expense.child("date").value?.toString() ?: ""
                        val categoryId = expense.child("categoryId").value?.toString() ?: ""
                        val imageBase64 = expense.child("image").value?.toString() ?: ""

                        totalAmount += amount

                        categoriesRef.child(categoryId).addListenerForSingleValueEvent(object : ValueEventListener {
                            override fun onDataChange(categorySnapshot: DataSnapshot) {
                                val categoryName = categorySnapshot.child("name").value?.toString() ?: "Unknown"

                                val cardView = LayoutInflater.from(this@Expense)
                                    .inflate(R.layout.expense_card_layout, expensesContainer, false)

                                cardView.findViewById<TextView>(R.id.expenseName).text = title
                                cardView.findViewById<TextView>(R.id.expenseAmount).text = "R$amount"
                                cardView.findViewById<TextView>(R.id.expenseDate).text = date
                                cardView.findViewById<TextView>(R.id.expenseDescription).text = description

                                val imageView = cardView.findViewById<ImageView>(R.id.receiptImage)
                                if (imageBase64.isNotEmpty()) {
                                    try {
                                        val decodedBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                                        val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                                        imageView.setImageBitmap(bitmap)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                        imageView.setImageDrawable(null)
                                    }
                                } else {
                                    imageView.setImageDrawable(null)
                                }

                                expensesContainer.addView(cardView)
                            }

                            override fun onCancelled(error: DatabaseError) {}
                        })
                    }
                    totalAllExpenses.text = "R$totalAmount"
                    if (expenseSnapshot.childrenCount == 0L) {
                        Toast.makeText(this@Expense, "No expenses found within the selected date range.", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onCancelled(error: DatabaseError) {}
            })
    }

    private fun fetchExpenses(uid: String) {
        val expensesRef = databaseRef.child("users").child(uid).child("expenses")
        val categoriesRef = databaseRef.child("users").child(uid).child("categories")

        expensesRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(expenseSnapshot: DataSnapshot) {
                var totalAmount = 0
                expensesContainer.removeAllViews()

                for (expense in expenseSnapshot.children) {
                    val title = expense.child("title").value?.toString() ?: ""
                    val description = expense.child("description").value?.toString() ?: ""
                    val amount = expense.child("amount").value?.toString()?.toIntOrNull() ?: 0
                    val date = expense.child("date").value?.toString() ?: ""
                    val categoryId = expense.child("categoryId").value?.toString() ?: ""
                    val imageBase64 = expense.child("image").value?.toString() ?: ""

                    totalAmount += amount

                    // Fetch category name
                    categoriesRef.child(categoryId).addListenerForSingleValueEvent(object : ValueEventListener {
                        override fun onDataChange(categorySnapshot: DataSnapshot) {
                            val categoryName = categorySnapshot.child("name").value?.toString() ?: "Unknown"

                            // Inflate and populate the expense card
                            val cardView = LayoutInflater.from(this@Expense)
                                .inflate(R.layout.expense_card_layout, expensesContainer, false)

                            cardView.findViewById<TextView>(R.id.expenseName).text = title
                            cardView.findViewById<TextView>(R.id.expenseAmount).text = "R$amount"
                            cardView.findViewById<TextView>(R.id.expenseDate).text = date
                            cardView.findViewById<TextView>(R.id.expenseDescription).text = description

                            // Load receipt image
                            val imageView = cardView.findViewById<ImageView>(R.id.receiptImage)
                            if (imageBase64.isNotEmpty()) {
                                try {
                                    val decodedBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                                    val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                                    imageView.setImageBitmap(bitmap)
                                } catch (e: Exception) {
                                    // Handle decoding error
                                    e.printStackTrace()
                                    imageView.setImageDrawable(null) // Default image
                                }
                            } else {
                                imageView.setImageDrawable(null) // Default image
                            }

                            expensesContainer.addView(cardView)
                        }

                        override fun onCancelled(error: DatabaseError) {}
                    })
                }

                totalAllExpenses.text = "R$totalAmount"
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }
}
