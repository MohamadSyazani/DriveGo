package com.utem.drivego.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.R
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityProfileBinding
import com.utem.drivego.ui.PHONE_ERROR_MESSAGE
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.booking.BookingHistoryActivity
import com.utem.drivego.ui.car.AdminReportActivity
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.ui.isValidPhoneDigits
import com.utem.drivego.ui.toFullPhone
import com.utem.drivego.ui.toPhoneDigits
import com.utem.drivego.viewmodel.CarViewModel
import com.utem.drivego.viewmodel.UserViewModel

/**
 * Module 1 (Member 1): ProfileActivity
 * Allows editing user profile & driving license in Room DB, toggling Dark Mode and
 * Display Currency in SharedPreferences, and inspecting/refreshing Live Frankfurter API rates.
 */
class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private lateinit var sessionManager: SessionManager
    private val userViewModel: UserViewModel by viewModels()
    private val carViewModel: CarViewModel by viewModels()

    private val currencies = listOf("MYR", "USD", "SGD")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.headerProfile.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)
        val userId = sessionManager.getUserId()

        binding.tvProfileHeaderName.text = sessionManager.getUserName()
        binding.tvProfileRole.text = sessionManager.getUserEmail()

        userViewModel.getUserLive(userId).observe(this) { user ->
            if (user != null) {
                binding.tvProfileHeaderName.text = user.fullName
                binding.etProfileName.setText(user.fullName)
                binding.etProfilePhone.setText(toPhoneDigits(user.phone))
                binding.etProfileLicense.setText(user.licenseNo)
            }
        }

        binding.btnSaveProfile.setOnClickListener {
            val name = binding.etProfileName.text.toString().trim()
            val phone = binding.etProfilePhone.text.toString().trim()
            val license = binding.etProfileLicense.text.toString().trim()
            if (name.isEmpty() || phone.isEmpty() || license.isEmpty()) {
                Toast.makeText(this, "Fields cannot be empty.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!isValidPhoneDigits(phone)) {
                Toast.makeText(this, PHONE_ERROR_MESSAGE, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            userViewModel.updateProfile(userId, name, toFullPhone(phone), license)
            sessionManager.updateUserName(name)
        }

        userViewModel.profileUpdateStatus.observe(this) { message ->
            message ?: return@observe
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            userViewModel.clearProfileStatus()
        }

        // SharedPreferences: Dark Mode Switch
        binding.switchDarkMode.isChecked = sessionManager.isDarkMode()
        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            sessionManager.setDarkMode(isChecked)
        }

        // Role-aware Display Currency Selector (Customers switch freely; Admin stays in MYR)
        if (sessionManager.isAdmin()) {
            binding.tvCurrencyLabel.visibility = View.GONE
            binding.spinnerCurrency.visibility = View.GONE
            binding.tvAdminCurrencyNote.visibility = View.VISIBLE
        } else {
            binding.tvCurrencyLabel.visibility = View.VISIBLE
            binding.spinnerCurrency.visibility = View.VISIBLE
            binding.tvAdminCurrencyNote.visibility = View.GONE

            val currencyAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, currencies)
            binding.spinnerCurrency.adapter = currencyAdapter
            val currentIdx = currencies.indexOf(sessionManager.getPreferredCurrency()).coerceAtLeast(0)
            binding.spinnerCurrency.setSelection(currentIdx, false)
            binding.spinnerCurrency.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val chosen = currencies[position]
                    if (chosen != sessionManager.getPreferredCurrency()) {
                        sessionManager.setPreferredCurrency(chosen)
                        Toast.makeText(this@ProfileActivity, "Currency switched to $chosen", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        // Live Frankfurter API Exchange Rate Card + Manual Refresh button
        updateRateCardUi()
        carViewModel.currencySummary.observe(this) {
            updateRateCardUi()
        }
        carViewModel.rateRefreshMessage.observe(this) { msg ->
            msg ?: return@observe
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            carViewModel.clearRateRefreshMessage()
        }
        binding.btnRefreshRates.setOnClickListener {
            binding.tvLiveRateSource.text = "Updating exchange rates..."
            carViewModel.refreshCurrencyRates(isManual = true)
        }

        binding.btnLogout.setOnClickListener {
            sessionManager.logout()
            Toast.makeText(this, "Signed out. Browsing as Guest.", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }

        setupBottomNav()
    }

    private fun updateRateCardUi() {
        binding.tvLiveRateValues.text = String.format(
            "1 MYR = $%.2f USD  •  S$%.2f SGD",
            sessionManager.getUsdRate(),
            sessionManager.getSgdRate()
        )
        binding.tvLiveRateSource.text = "Updated: ${sessionManager.getRateDate()}"
    }

    private fun setupBottomNav() {
        onBackPressedDispatcher.addCallback(this) {
            val intent = Intent(this@ProfileActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }

        binding.bottomNav.menu.findItem(R.id.nav_report)?.isVisible = sessionManager.isAdmin()
        binding.bottomNav.selectedItemId = R.id.nav_profile
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_bookings -> {
                    startActivity(Intent(this, BookingHistoryActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_report -> {
                    if (sessionManager.isAdmin()) {
                        startActivity(Intent(this, AdminReportActivity::class.java))
                        finish()
                        true
                    } else {
                        false
                    }
                }
                R.id.nav_profile -> true
                else -> false
            }
        }
    }
}
