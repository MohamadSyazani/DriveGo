package com.utem.drivego.ui.booking

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityInspectionBinding
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.payment.PaymentActivity
import com.utem.drivego.viewmodel.BookingViewModel
import com.utem.drivego.worker.RentalReminderWorker

/**
 * Module 3 (Member 3): InspectionActivity (Unique Feature)
 * Digital Pre-Pickup Car Inspection Checklist before finalizing the booking in Room DB.
 */
class InspectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityInspectionBinding
    private lateinit var sessionManager: SessionManager
    private val bookingViewModel: BookingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityInspectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnConfirmBooking.applyNavBarBottomMargin()
        sessionManager = SessionManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val carId = intent.getLongExtra(EXTRA_CAR_ID, -1L)
        val carTitle = intent.getStringExtra(EXTRA_CAR_TITLE) ?: ""
        val carPlate = intent.getStringExtra(EXTRA_CAR_PLATE) ?: ""
        val pickupMillis = intent.getLongExtra(EXTRA_PICKUP_MILLIS, System.currentTimeMillis())
        val returnMillis = intent.getLongExtra(EXTRA_RETURN_MILLIS, System.currentTimeMillis())
        val totalDays = intent.getIntExtra(EXTRA_TOTAL_DAYS, 1)
        val location = intent.getStringExtra(EXTRA_LOCATION) ?: ""
        val promoCode = intent.getStringExtra(EXTRA_PROMO_CODE) ?: ""
        val totalPriceMyr = intent.getDoubleExtra(EXTRA_TOTAL_PRICE_MYR, 0.0)

        if (carId == -1L) {
            finish()
            return
        }

        binding.tvInspectionHeader.text = "Inspect: $carTitle ($carPlate)"
        binding.tvInspectionSummary.text =
            "Location: $location • $totalDays day(s) • Total: ${sessionManager.formatPrice(totalPriceMyr)}"

        binding.btnConfirmBooking.setOnClickListener {
            val allChecked = binding.cbExterior.isChecked &&
                    binding.cbTires.isChecked &&
                    binding.cbFuel.isChecked &&
                    binding.cbLights.isChecked &&
                    binding.cbInterior.isChecked

            if (!allChecked) {
                Toast.makeText(
                    this,
                    "Please complete all 5 digital inspection checks before confirming.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val notes = binding.etInspectionNotes.text.toString().trim()
                .ifEmpty { "All 5 safety checkpoints verified." }

            val booking = BookingEntity(
                userId = sessionManager.getUserId(),
                carId = carId,
                carTitle = carTitle,
                plateNo = carPlate,
                pickupDateMillis = pickupMillis,
                returnDateMillis = returnMillis,
                totalDays = totalDays,
                pickupLocation = location,
                promoCode = promoCode,
                totalPriceMyr = totalPriceMyr,
                inspectionPassed = true,
                inspectionNotes = notes
            )

            binding.btnConfirmBooking.isEnabled = false
            bookingViewModel.confirmBooking(booking)
        }

        bookingViewModel.bookingFailed.observe(this) { failed ->
            if (!failed) return@observe
            binding.btnConfirmBooking.isEnabled = false
            binding.btnConfirmBooking.text = "Car No Longer Available"
            Toast.makeText(
                this,
                "Sorry, $carTitle is no longer available. Please choose another car.",
                Toast.LENGTH_LONG
            ).show()
        }

        bookingViewModel.bookingCreatedId.observe(this) { bookingId ->
            bookingId ?: return@observe
            sessionManager.clearClaimedPromoCode()
            RentalReminderWorker.scheduleHoldExpiryCheck(this)

            Toast.makeText(this, "Booking #$bookingId reserved. Please pay within 10 minutes.", Toast.LENGTH_LONG).show()
            bookingViewModel.clearBookingCreated()

            val historyIntent = Intent(this, BookingHistoryActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val paymentIntent = Intent(this, PaymentActivity::class.java).apply {
                putExtra(PaymentActivity.EXTRA_BOOKING_ID, bookingId)
            }
            startActivities(arrayOf(historyIntent, paymentIntent))
            finish()
        }
    }

    companion object {
        const val EXTRA_CAR_ID = "extra_car_id"
        const val EXTRA_CAR_TITLE = "extra_car_title"
        const val EXTRA_CAR_PLATE = "extra_car_plate"
        const val EXTRA_PICKUP_MILLIS = "extra_pickup_millis"
        const val EXTRA_RETURN_MILLIS = "extra_return_millis"
        const val EXTRA_TOTAL_DAYS = "extra_total_days"
        const val EXTRA_LOCATION = "extra_location"
        const val EXTRA_PROMO_CODE = "extra_promo_code"
        const val EXTRA_TOTAL_PRICE_MYR = "extra_total_price_myr"
    }
}
