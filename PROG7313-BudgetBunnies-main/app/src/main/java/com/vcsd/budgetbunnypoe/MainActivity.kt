package com.vcsd.budgetbunnypoe

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize Firebase Auth
        auth = FirebaseAuth.getInstance()
        // Set up the button click listener for loginButton
        val loginTextView = findViewById<TextView>(R.id.textView4)

        loginTextView.setOnClickListener {
            val intent = Intent(this, MainActivity2::class.java)
            startActivity(intent)
        }

        // Get views
        val emailEditText: EditText = findViewById(R.id.editTextTextEmailAddress)
        val passwordEditText: EditText = findViewById(R.id.editTextTextPassword)
        val createAccountButton: Button = findViewById(R.id.createAccountbtn)

        // Set up the create account button click listener
        createAccountButton.setOnClickListener {
            val email = emailEditText.text.toString()
            val password = passwordEditText.text.toString()

            // Input validation
            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill in both email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Create account using Firebase Auth
            createAccount(email, password)
        }
    }

    // Function to create a new user account
    private fun createAccount(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    // Sign up successful, navigate to next screen
                    val user = auth.currentUser
                    Toast.makeText(this, "Account created successfully", Toast.LENGTH_SHORT).show()

                    // Go to MainActivity2 (or whichever activity you need)
                    val intent = Intent(this, MainActivity2::class.java)
                    startActivity(intent)
                    finish() // Optionally close the current activity
                } else {
                    // If sign up fails, display a message to the user
                    Toast.makeText(this, "Authentication failed: ${task.exception?.message}", Toast.LENGTH_SHORT).show()
                }
            }
    }
}

