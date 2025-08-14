package com.vcsd.budgetbunnypoe

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*

class AddExpense : AppCompatActivity() {

    private lateinit var categorySpinner: Spinner
    private lateinit var titleInput: EditText
    private lateinit var amountInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var dateDisplay: TextView
    private lateinit var addExpenseButton: Button
    private lateinit var takePictureButton: Button
    private lateinit var chooseFromGalleryButton: Button

    private var imageBase64: String? = null
    private val CAMERA_REQUEST_CODE = 1001
    private val GALLERY_REQUEST_CODE = 1002

    private val categoryMap = mutableMapOf<String, String>() // name -> id

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_expense)
        val backButton = findViewById<ImageButton>(R.id.backButton)
        backButton.setOnClickListener {
            val intent = Intent(this, Expense::class.java)
            startActivity(intent)
            finish() // Optional: closes the current activity so it’s not in the back stack
        }

        categorySpinner = findViewById(R.id.categorySpinner)
        titleInput = findViewById(R.id.titleInput)
        amountInput = findViewById(R.id.amountInput)
        descriptionInput = findViewById(R.id.descriptionInput)
        dateDisplay = findViewById(R.id.dateDisplay)
        addExpenseButton = findViewById(R.id.addExpenseButton)
        takePictureButton = findViewById(R.id.takePictureButton)
        chooseFromGalleryButton = findViewById(R.id.chooseFromGalleryButton)

        dateDisplay.setOnClickListener {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH)
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val datePicker = DatePickerDialog(this, { _, selectedYear, selectedMonth, selectedDay ->
                val selectedDate = String.format("%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
                dateDisplay.text = selectedDate
            }, year, month, day)

            datePicker.show()
        }


        takePictureButton.setOnClickListener {
            val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            startActivityForResult(cameraIntent, CAMERA_REQUEST_CODE)
        }

        chooseFromGalleryButton.setOnClickListener {
            val galleryIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(galleryIntent, GALLERY_REQUEST_CODE)
        }

        addExpenseButton.setOnClickListener {
            saveExpense()
        }

        fetchCategoriesFromDatabase()
    }

    private fun fetchCategoriesFromDatabase() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return

        // Replace the default Firebase URL with the Europe-based URL
        val database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app")
        val dbRef = database.getReference("users").child(userId).child("categories")

        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val categories = mutableListOf<String>()
                Log.d("AddExpense", "Fetched categories: $categories")
                for (categorySnap in snapshot.children) {
                    val categoryId = categorySnap.key ?: continue
                    val categoryName = categorySnap.child("name").getValue(String::class.java)
                    if (!categoryName.isNullOrEmpty()) {
                        categories.add(categoryName)
                        categoryMap[categoryName] = categoryId
                    }
                }

                if (categories.isNotEmpty()) {
                    val adapter = ArrayAdapter(this@AddExpense, R.layout.spinner_item, categories)

                    categorySpinner.adapter = adapter
                } else {
                    Toast.makeText(this@AddExpense, "No categories found. Please create one first.", Toast.LENGTH_LONG).show()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@AddExpense, "Failed to load categories: ${error.message}", Toast.LENGTH_LONG).show()
            }
        })
    }


    private fun saveExpense() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val title = titleInput.text.toString().trim()
        val amount = amountInput.text.toString().trim()
        val description = descriptionInput.text.toString().trim()
        val date = dateDisplay.text.toString()

        if (title.isEmpty() || amount.isEmpty()) {
            Toast.makeText(this, "Title and amount are required!", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedCategory = categorySpinner.selectedItem?.toString()
        val selectedCategoryId = categoryMap[selectedCategory]

        if (selectedCategoryId == null) {
            Toast.makeText(this, "Invalid category selected.", Toast.LENGTH_SHORT).show()
            return
        }

        val database = FirebaseDatabase.getInstance("https://budgetbunny-7d6c9-default-rtdb.europe-west1.firebasedatabase.app")
        val dbRef = database.getReference("users").child(userId).child("expenses").push()

        val expenseData = mapOf(
            "title" to title,
            "amount" to amount,
            "description" to description,
            "date" to date,
            "categoryId" to selectedCategoryId,
            "image" to imageBase64
        )

        dbRef.setValue(expenseData).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                Toast.makeText(this, "Expense added successfully!", Toast.LENGTH_SHORT).show()
                val intent = Intent(this, Expense::class.java)
                startActivity(intent)
                finish() // Go back to previous screen
            } else {
                Toast.makeText(this, "Failed to add expense: ${task.exception?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }


    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode == Activity.RESULT_OK && data != null) {
            val bitmap: Bitmap? = when (requestCode) {
                CAMERA_REQUEST_CODE -> data.extras?.get("data") as? Bitmap
                GALLERY_REQUEST_CODE -> {
                    val uri: Uri? = data.data
                    uri?.let {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                            val source = ImageDecoder.createSource(contentResolver, it)
                            ImageDecoder.decodeBitmap(source)
                        } else {
                            @Suppress("DEPRECATION")
                            MediaStore.Images.Media.getBitmap(contentResolver, it)
                        }
                    }
                }
                else -> null
            }

            bitmap?.let {
                imageBase64 = encodeImageToBase64(it)
                Toast.makeText(this, "Image attached!", Toast.LENGTH_SHORT).show()
            }
        }
    }


    private fun encodeImageToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 50, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.NO_WRAP)
    }
}

