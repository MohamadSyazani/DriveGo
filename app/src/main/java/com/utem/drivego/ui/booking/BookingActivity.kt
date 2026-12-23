package com.utem.drivego.ui.booking

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.utem.drivego.R
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityBookingBinding
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.viewmodel.BookingViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Module 3 (Member 3): BookingActivity
 * Handles pickup/return DatePicker selection, pickup hub selection,
 * one-time-per-account promo voucher validation (Room DB check),
 * and passes the booking draft to InspectionActivity.
 */
class BookingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBookingBinding
    private lateinit var sessionManager: SessionManager
    private val bookingViewModel: BookingViewModel by viewModels()

    private var carId: Long = -1L
    private var carTitle: String = ""
    private var carPlate: String = ""
    private var carFuelType: String = "Petrol"
    private var pricePerDayMyr: Double = 0.0

    private val pickupCalendar: Calendar = Calendar.getInstance()
    private val returnCalendar: Calendar = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, 1)
    }

    private var appliedPromoCode: String = ""
    private var usedPromoCodes: Set<String> = emptySet()
    private var hasAutoAppliedPromo: Boolean = false
    private var totalDays: Int = 1
    private var finalTotalMyr: Double = 0.0

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val pickupLocations = listOf(
        "UTeM Main Campus (Durian Tunggal)",
        "UTeM Technology Campus (Ayer Keroh)",
        "Melaka Sentral Bus Terminal",
        "Bandar Hilir Tourist Hub",
        "Ayer Keroh Toll Plaza Hub"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnGoToInspection.applyNavBarBottomMargin()
        sessionManager = SessionManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        carId = intent.getLongExtra(EXTRA_CAR_ID, -1L)
        carTitle = intent.getStringExtra(EXTRA_CAR_TITLE) ?: ""
        carPlate = intent.getStringExtra(EXTRA_CAR_PLATE) ?: ""
        carFuelType = intent.getStringExtra(EXTRA_FUEL_TYPE) ?: "Petrol"
        pricePerDayMyr = intent.getDoubleExtra(EXTRA_PRICE_PER_DAY, 0.0)

        if (carId == -1L) {
            finish()
            return
        }

        binding.tvSelectedCar.text = "$carTitle ($carPlate)"
        binding.tvSelectedRate.text = "${sessionManager.formatPrice(pricePerDayMyr)} / day • $carFuelType"

        val locAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, pickupLocations)
        binding.spinnerLocation.adapter = locAdapter

        binding.btnPickupDate.setOnClickListener { showDatePicker(isPickup = true) }
        binding.btnReturnDate.setOnClickListener { showDatePicker(isPickup = false) }

        binding.btnApplyPromo.setOnClickListener {
            val entered = binding.etPromoCode.text.toString().trim().uppercase()
            validateAndApplyPromo(entered, showInvalidToast = true)
        }

        binding.btnGoToInspection.setOnClickListener {
            val location = pickupLocations[binding.spinnerLocation.selectedItemPosition]
            lifecycleScope.launch {
                // Final Room DB safeguard before proceeding to Inspection
                if (appliedPromoCode.isNotEmpty() &&
                    bookingViewModel.hasUserUsedPromo(sessionManager.getUserId(), appliedPromoCode)
                ) {
                    val blocked = appliedPromoCode
                    appliedPromoCode = ""
                    recalculateTotal()
                    showPromoError("Promo $blocked has already been used on this account (1x limit).")
                    Toast.makeText(
                        this@BookingActivity,
                        "Promo $blocked can only be used once per account.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                val intent = Intent(this@BookingActivity, InspectionActivity::class.java).apply {
                    putExtra(InspectionActivity.EXTRA_CAR_ID, carId)
                    putExtra(InspectionActivity.EXTRA_CAR_TITLE, carTitle)
                    putExtra(InspectionActivity.EXTRA_CAR_PLATE, carPlate)
                    putExtra(InspectionActivity.EXTRA_PICKUP_MILLIS, pickupCalendar.timeInMillis)
                    putExtra(InspectionActivity.EXTRA_RETURN_MILLIS, returnCalendar.timeInMillis)
                    putExtra(InspectionActivity.EXTRA_TOTAL_DAYS, totalDays)
                    putExtra(InspectionActivity.EXTRA_LOCATION, location)
                    putExtra(InspectionActivity.EXTRA_PROMO_CODE, appliedPromoCode)
                    putExtra(InspectionActivity.EXTRA_TOTAL_PRICE_MYR, finalTotalMyr)
                }
                startActivity(intent)
            }
        }

        updateDateButtons()
        setupBookingCurrencyToggle()
        recalculateTotal()

        if (sessionManager.isAdmin()) {
            // Promo vouchers are exclusively for Customer accounts
            binding.layoutPromoSection.visibility = View.GONE
        } else {
            // Observe all promo codes already redeemed by this user account
            bookingViewModel.getUsedPromoCodes(sessionManager.getUserId()).observe(this) { codes ->
                usedPromoCodes = codes.map { it.uppercase() }.toSet()

                if (!hasAutoAppliedPromo) {
                    hasAutoAppliedPromo = true
                    val claimedPromo = sessionManager.getClaimedPromoCode()
                    if (claimedPromo.isNotEmpty()) {
                        if (usedPromoCodes.contains(claimedPromo.uppercase())) {
                            sessionManager.clearClaimedPromoCode()
                            showPromoError("Promo $claimedPromo was already used on this account (1x limit).")
                        } else {
                            binding.etPromoCode.setText(claimedPromo)
                            if (claimedPromo == "WEEKEND15" && totalDays < 3) {
                                returnCalendar.timeInMillis = pickupCalendar.timeInMillis
                                returnCalendar.add(Calendar.DAY_OF_MONTH, 3)
                                updateDateButtons()
                                recalculateTotal()
                            }
                            validateAndApplyPromo(claimedPromo, showInvalidToast = false)
                        }
                    }
                }
            }
        }
    }

    private fun validateAndApplyPromo(code: String, showInvalidToast: Boolean) {
        if (code.isEmpty()) {
            appliedPromoCode = ""
            binding.tvPromoStatus.visibility = View.GONE
            recalculateTotal()
            return
        }

        lifecycleScope.launch {
            val alreadyUsed = usedPromoCodes.contains(code) ||
                bookingViewModel.hasUserUsedPromo(sessionManager.getUserId(), code)

            if (alreadyUsed) {
                appliedPromoCode = ""
                if (sessionManager.getClaimedPromoCode().equals(code, ignoreCase = true)) {
                    sessionManager.clearClaimedPromoCode()
                }
                showPromoError("Promo $code has already been used on this account (1x per account).")
                if (showInvalidToast) {
                    Toast.makeText(
                        this@BookingActivity,
                        "You have already redeemed $code once on this account.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                recalculateTotal()
                return@launch
            }

            when (code) {
                "UTEM10" -> {
                    appliedPromoCode = code
                    showPromoSuccess("Promo applied: 10% UTeM student discount!")
                }
                "FIRST20" -> {
                    appliedPromoCode = code
                    showPromoSuccess("Promo applied: RM 20.00 new user rebate!")
                }
                "WEEKEND15" -> {
                    if (totalDays >= 3) {
                        appliedPromoCode = code
                        showPromoSuccess("Promo applied: 15% Roadtrip discount (3+ days)!")
                    } else {
                        appliedPromoCode = ""
                        showPromoError("WEEKEND15 requires a minimum of 3 rental days.")
                    }
                }
                "EVGREEN25" -> {
                    if (carFuelType.equals("EV", ignoreCase = true) ||
                        carFuelType.equals("Hybrid", ignoreCase = true)
                    ) {
                        appliedPromoCode = code
                        showPromoSuccess("Promo applied: RM 25.00 Go Green EV/Hybrid discount!")
                    } else {
                        appliedPromoCode = ""
                        showPromoError("EVGREEN25 is valid for EV or Hybrid cars only.")
                    }
                }
                else -> {
                    appliedPromoCode = ""
                    binding.tvPromoStatus.visibility = View.GONE
                    if (showInvalidToast) {
                        Toast.makeText(
                            this@BookingActivity,
                            "Invalid code. Try UTEM10, FIRST20, WEEKEND15, or EVGREEN25.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            recalculateTotal()
        }
    }

    private fun showPromoSuccess(message: String) {
        binding.tvPromoStatus.visibility = View.VISIBLE
        binding.tvPromoStatus.setTextColor(ContextCompat.getColor(this, R.color.status_available))
        binding.tvPromoStatus.text = message
    }

    private fun showPromoError(message: String) {
        binding.tvPromoStatus.visibility = View.VISIBLE
        binding.tvPromoStatus.setTextColor(ContextCompat.getColor(this, R.color.status_rented))
        binding.tvPromoStatus.text = message
    }

    private fun showDatePicker(isPickup: Boolean) {
        val target = if (isPickup) pickupCalendar else returnCalendar
        val dialog = DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                target.set(year, month, dayOfMonth)
                if (returnCalendar.timeInMillis <= pickupCalendar.timeInMillis) {
                    returnCalendar.timeInMillis = pickupCalendar.timeInMillis
                    returnCalendar.add(Calendar.DAY_OF_MONTH, 1)
                }
                updateDateButtons()
                recalculateTotal()
                val enteredCode = binding.etPromoCode.text.toString().trim().uppercase()
                if (enteredCode.isNotEmpty()) {
                    validateAndApplyPromo(enteredCode, showInvalidToast = false)
                }
            },
            target.get(Calendar.YEAR),
            target.get(Calendar.MONTH),
            target.get(Calendar.DAY_OF_MONTH)
        )
        dialog.datePicker.minDate = System.currentTimeMillis() - 1000
        dialog.show()
    }

    private fun updateDateButtons() {
        binding.btnPickupDate.text = "Pickup:\n${dateFormat.format(pickupCalendar.time)}"
        binding.btnReturnDate.text = "Return:\n${dateFormat.format(returnCalendar.time)}"
    }

    private fun recalculateTotal() {
        val diffMillis = (returnCalendar.timeInMillis - pickupCalendar.timeInMillis).coerceAtLeast(0L)
        totalDays = TimeUnit.MILLISECONDS.toDays(diffMillis).toInt().coerceAtLeast(1)

        val subtotal = pricePerDayMyr * totalDays
        val discount = when (appliedPromoCode) {
            "UTEM10" -> subtotal * 0.10
            "FIRST20" -> 20.0
            "WEEKEND15" -> if (totalDays >= 3) subtotal * 0.15 else 0.0
            "EVGREEN25" -> 25.0
            else -> 0.0
        }
        finalTotalMyr = (subtotal - discount).coerceAtLeast(0.0)

        val breakdown = buildString {
            append("Duration: $totalDays day(s)\n")
            append("Subtotal: ${sessionManager.formatPrice(subtotal)}")
            if (discount > 0.0) {
                append("\nDiscount ($appliedPromoCode): -${sessionManager.formatPrice(discount)}")
            }
        }

        binding.tvPriceBreakdown.text = breakdown
        binding.tvTotalPrice.text = "Total: ${sessionManager.formatPrice(finalTotalMyr)}"
        binding.tvSelectedRate.text = "${sessionManager.formatPrice(pricePerDayMyr)} / day • $carFuelType"

        if (sessionManager.getEffectiveCurrency() != "MYR") {
            binding.tvTotalMyrRef.visibility = View.VISIBLE
            binding.tvTotalMyrRef.text = "≈ ${sessionManager.formatMyrReference(finalTotalMyr)}"
        } else {
            binding.tvTotalMyrRef.visibility = View.GONE
        }
    }

    private fun setupBookingCurrencyToggle() {
        if (sessionManager.isAdmin()) {
            binding.chipGroupBookingCurrency.visibility = View.GONE
            return
        }
        binding.chipGroupBookingCurrency.visibility = View.VISIBLE
        when (sessionManager.getEffectiveCurrency()) {
            "USD" -> binding.chipBookUsd.isChecked = true
            "SGD" -> binding.chipBookSgd.isChecked = true
            else -> binding.chipBookMyr.isChecked = true
        }
        binding.chipGroupBookingCurrency.setOnCheckedStateChangeListener { _, checkedIds ->
            val selected = when (checkedIds.firstOrNull()) {
                R.id.chipBookUsd -> "USD"
                R.id.chipBookSgd -> "SGD"
                else -> "MYR"
            }
            if (selected != sessionManager.getPreferredCurrency()) {
                sessionManager.setPreferredCurrency(selected)
                recalculateTotal()
            }
        }
    }

    companion object {
        const val EXTRA_CAR_ID = "extra_car_id"
        const val EXTRA_CAR_TITLE = "extra_car_title"
        const val EXTRA_CAR_PLATE = "extra_car_plate"
        const val EXTRA_PRICE_PER_DAY = "extra_price_per_day"
        const val EXTRA_FUEL_TYPE = "extra_fuel_type"
    }
}
