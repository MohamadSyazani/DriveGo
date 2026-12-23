package com.utem.drivego.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityRegisterBinding
import com.utem.drivego.ui.PHONE_ERROR_MESSAGE
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.car.CarDetailActivity
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.ui.isValidPhoneDigits
import com.utem.drivego.ui.toFullPhone
import com.utem.drivego.viewmodel.UserViewModel

/**
 * Module 1 (Member 1): RegisterActivity
 * Registers new customer account in Room DB and signs them in immediately.
 */
class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var sessionManager: SessionManager
    private val userViewModel: UserViewModel by viewModels()
    private var pendingCarId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.root.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)
        pendingCarId = intent.getLongExtra(LoginActivity.EXTRA_PENDING_CAR_ID, -1L)

        binding.btnRegister.setOnClickListener {
            val fullName = binding.etFullName.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val phone = binding.etPhone.text.toString().trim()
            val license = binding.etLicense.text.toString().trim()
            val password = binding.etPassword.text.toString()

            when {
                fullName.isEmpty() || email.isEmpty() || phone.isEmpty() || license.isEmpty() -> {
                    Toast.makeText(this, "Please fill in all required fields.", Toast.LENGTH_SHORT).show()
                }
                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    Toast.makeText(this, "Please enter a valid email address.", Toast.LENGTH_SHORT).show()
                }
                !isValidPhoneDigits(phone) -> {
                    Toast.makeText(this, PHONE_ERROR_MESSAGE, Toast.LENGTH_LONG).show()
                }
                password.length < 6 -> {
                    Toast.makeText(this, "Password must be at least 6 characters.", Toast.LENGTH_SHORT).show()
                }
                else -> {
                    userViewModel.register(fullName, email, password, toFullPhone(phone), license)
                }
            }
        }

        binding.tvBackToLogin.setOnClickListener {
            finish()
        }

        userViewModel.authResult.observe(this) { result ->
            result ?: return@observe
            result.onSuccess { user ->
                sessionManager.saveLoginSession(
                    userId = user.userId,
                    fullName = user.fullName,
                    email = user.email,
                    role = user.role,
                    rememberMe = true
                )
                Toast.makeText(this, "Account created! Welcome, ${user.fullName}", Toast.LENGTH_SHORT).show()

                if (pendingCarId != -1L) {
                    val mainIntent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    val detailIntent = Intent(this, CarDetailActivity::class.java).apply {
                        putExtra(CarDetailActivity.EXTRA_CAR_ID, pendingCarId)
                    }
                    startActivities(arrayOf(mainIntent, detailIntent))
                } else {
                    val intent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                }
                finish()
            }.onFailure { err ->
                Toast.makeText(this, err.message ?: "Registration failed.", Toast.LENGTH_SHORT).show()
            }
            userViewModel.clearAuthResult()
        }
    }
}
