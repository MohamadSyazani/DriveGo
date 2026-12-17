package com.utem.drivego.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityLoginBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.car.CarDetailActivity
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.viewmodel.UserViewModel

/**
 * Module 1 (Member 1): LoginActivity
 * Authenticates users against Room DB and saves session in SharedPreferences.
 * Supports redirecting back to a selected car if triggered from Guest Mode.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionManager: SessionManager
    private val userViewModel: UserViewModel by viewModels()
    private var pendingCarId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.root.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)
        pendingCarId = intent.getLongExtra(EXTRA_PENDING_CAR_ID, -1L)

        if (sessionManager.isRememberMe()) {
            binding.etEmail.setText(sessionManager.getSavedEmail())
            binding.cbRememberMe.isChecked = true
        }

        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please enter email and password.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            userViewModel.login(email, password)
        }

        binding.tvRegisterLink.setOnClickListener {
            val regIntent = Intent(this, RegisterActivity::class.java).apply {
                putExtra(EXTRA_PENDING_CAR_ID, pendingCarId)
            }
            startActivity(regIntent)
        }

        binding.btnContinueGuest.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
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
                    rememberMe = binding.cbRememberMe.isChecked
                )
                val claimed = sessionManager.getClaimedPromoCode()
                val welcomeMsg = if (!sessionManager.isAdmin() && claimed.isNotEmpty()) {
                    "Welcome back, ${user.fullName}! Promo $claimed is ready."
                } else {
                    "Welcome back, ${user.fullName}!"
                }
                Toast.makeText(this, welcomeMsg, Toast.LENGTH_SHORT).show()

                if (pendingCarId != -1L) {
                    val detailIntent = Intent(this, CarDetailActivity::class.java).apply {
                        putExtra(CarDetailActivity.EXTRA_CAR_ID, pendingCarId)
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(detailIntent)
                } else {
                    val mainIntent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(mainIntent)
                }
                finish()
            }.onFailure { err ->
                Toast.makeText(this, err.message ?: "Login failed.", Toast.LENGTH_SHORT).show()
            }
            userViewModel.clearAuthResult()
        }
    }

    companion object {
        const val EXTRA_PENDING_CAR_ID = "extra_pending_car_id"
    }
}
