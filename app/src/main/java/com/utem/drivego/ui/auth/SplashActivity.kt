package com.utem.drivego.ui.auth

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivitySplashBinding
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.worker.RentalReminderWorker

/**
 * Module 1 (Member 1): SplashActivity
 * Applies saved Dark Mode preference, initializes Room DB & WorkManager,
 * and opens MainActivity directly in Guest/Promo Showcase mode (KFC style).
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        val sessionManager = SessionManager(this)
        sessionManager.applySavedTheme()

        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        AppDatabase.getInstance(this)
        RentalReminderWorker.schedulePeriodicCheck(this)

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 1200L)
    }
}
