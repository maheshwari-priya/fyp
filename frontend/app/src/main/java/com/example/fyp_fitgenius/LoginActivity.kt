package com.example.fyp_fitgenius

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var googleSignInClient: GoogleSignInClient

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                firebaseAuthWithGoogle(account.idToken!!)
            } catch (e: ApiException) {
                Toast.makeText(this, "Google Sign-In failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        // Initialize Firebase Auth
        auth = FirebaseAuth.getInstance()

        // Configure Google Sign-In using the Firebase-generated web client ID, with a safe fallback for this project.
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getWebClientId())
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Bind Views
        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val btnGoogleLogin = findViewById<LinearLayout>(R.id.btnGoogleLogin)
        val tvSignupLink = findViewById<TextView>(R.id.tvSignupLink)
        val btnServerConfig = findViewById<ImageView>(R.id.btnServerConfig)

        // Server Configuration Button
        btnServerConfig.setOnClickListener {
            val prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
            val currentUrl = prefs.getString("backendUrl", "http://192.168.1.103:8000")

            val input = EditText(this)
            input.setText(currentUrl)

            AlertDialog.Builder(this)
                .setTitle("Backend Server URL")
                .setMessage("Enter the tunneling URL (e.g., ngrok or localtunnel):")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val newUrl = input.text.toString().trim().removeSuffix("/")
                    prefs.edit().putString("backendUrl", newUrl).apply()
                    Toast.makeText(this, "Backend URL saved!", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Traditional Login Button
        btnLogin.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill out all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this) { task ->
                    if (!task.isSuccessful) {
                        Toast.makeText(this, task.exception?.message ?: "Login failed", Toast.LENGTH_LONG).show()
                        return@addOnCompleteListener
                    }

                    val user = auth.currentUser
                    if (user == null) {
                        Toast.makeText(this, "Authentication failed. Please try again.", Toast.LENGTH_LONG).show()
                        return@addOnCompleteListener
                    }

                    if (!user.isEmailVerified) {
                        user.sendEmailVerification()
                        Toast.makeText(this, "Please verify your email before continuing.", Toast.LENGTH_LONG).show()
                        return@addOnCompleteListener
                    }

                    saveUserProfile(user.uid, user.displayName ?: email, user.email ?: email, "email")
                    Toast.makeText(this, "Login successful!", Toast.LENGTH_SHORT).show()
                    navigateToDashboard()
                }
        }

        // Google Login Button
        btnGoogleLogin.setOnClickListener {
            val signInIntent = googleSignInClient.signInIntent
            googleSignInLauncher.launch(signInIntent)
        }

        // New here? Sign Up Link
        tvSignupLink.setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
            finish()
        }
    }

    private fun getWebClientId(): String {
        return "116162742007-nia1uhbu94r9t78gtv4ms4h1qcpfu3oi.apps.googleusercontent.com"
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (!task.isSuccessful) {
                    Toast.makeText(this, "Google authentication failed: ${task.exception?.localizedMessage}", Toast.LENGTH_LONG).show()
                    return@addOnCompleteListener
                }

                val user = auth.currentUser
                if (user != null) {
                    saveUserProfile(user.uid, user.displayName ?: user.email ?: "User", user.email ?: "", "google")
                }

                Toast.makeText(this, "Google Login successful!", Toast.LENGTH_SHORT).show()
                navigateToDashboard()
            }
    }

    private fun saveUserProfile(uid: String, fullName: String, email: String, provider: String) {
        val db = FirebaseFirestore.getInstance()
        val profile = hashMapOf(
            "uid" to uid,
            "fullName" to fullName,
            "email" to email,
            "provider" to provider,
            "age" to "",
            "gender" to "",
            "height" to "",
            "weight" to "",
            "activityLevel" to "",
            "exerciseFrequency" to "",
            "sleepDuration" to "",
            "fitnessGoal" to "",
            "updatedAt" to System.currentTimeMillis()
        )

        db.collection("users").document(uid)
            .set(profile, SetOptions.merge())
            .addOnFailureListener {
                Toast.makeText(this, "Could not save profile to Firestore", Toast.LENGTH_SHORT).show()
            }
    }

    private fun navigateToDashboard() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
