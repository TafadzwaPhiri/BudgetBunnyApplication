package com.vcsd.budgetbunnypoe

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase


data class CreateCategory(
    val name: String? = null,
    val minAmount: Double? = null,
    val maxAmount: Double? = null
)

class AddCategory : AppCompatActivity() {
    private lateinit var titleInput: EditText
    private lateinit var minInput: EditText
    private lateinit var maxInput: EditText
    private lateinit var addBtn: Button
    private lateinit var database: DatabaseReference
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_add_category)

// Firebase setup
        auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid
        database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app").getReference("users/$uid/categories")

        if (uid == null) {
            Toast.makeText(this, "User not logged in!", Toast.LENGTH_LONG).show()
            return
        }


        // Views
        titleInput = findViewById(R.id.titleInput)
        minInput = findViewById(R.id.amountInputmin)
        maxInput = findViewById(R.id.amountInputmax)
        addBtn = findViewById(R.id.addExpenseButton)

        addBtn.setOnClickListener {
            val name = titleInput.text.toString().trim()
            val min = minInput.text.toString().toDoubleOrNull()
            val max = maxInput.text.toString().toDoubleOrNull()

            if (name.isEmpty() || min == null || max == null) {
                Toast.makeText(this, "Fill in all fields correctly", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val categoryId = database.push().key!!

            val newCategory = CreateCategory(name, min, max)

            database.child(categoryId).setValue(newCategory)
                .addOnSuccessListener {
                    Toast.makeText(this, "Category added!", Toast.LENGTH_SHORT).show()
                    val intent = Intent(this, Category::class.java)
                    startActivity(intent)
                    finish() // Close the activity
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        }

        val backButton = findViewById<ImageButton>(R.id.backButton)
        backButton.setOnClickListener {
            val intent = Intent(this, Category::class.java)
            startActivity(intent)
            finish() // Optional: closes the current activity so it’s not in the back stack
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }
}

