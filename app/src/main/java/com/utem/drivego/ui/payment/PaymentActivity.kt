package com.utem.drivego.ui.payment

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityPaymentBinding
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.car.CarImageHelper
import com.utem.drivego.viewmodel.BookingViewModel
import com.utem.drivego.viewmodel.CarViewModel
import com.utem.drivego.viewmodel.PaymentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PaymentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPaymentBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var countdown: PaymentCountdown
    private val paymentViewModel: PaymentViewModel by viewModels()
    private val bookingViewModel: BookingViewModel by viewModels()
    private val carViewModel: CarViewModel by viewModels()

    private var currentBooking: BookingEntity? = null
    private var selectedMethod = PaymentMethod.FPX
    private var hasOpenedReceipt = false
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private val methodOptions = listOf(
        PaymentOption("FPX Online Banking", "Log in to your bank and approve with TAC", R.drawable.ic_pay_bank),
        PaymentOption("E-Wallet", "Pay with your wallet and 6-digit PIN", R.drawable.ic_pay_wallet),
        PaymentOption("Credit / Debit Card", "Card payment with OTP verification", R.drawable.ic_pay_card)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPaymentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnPayNow.applyNavBarBottomMargin()
        binding.toolbar.setNavigationOnClickListener { finish() }
        countdown = PaymentCountdown(binding.tvPaymentTimer) { paymentViewModel.releaseExpiredHolds() }

        sessionManager = SessionManager(this)
        val bookingId = intent.getLongExtra(EXTRA_BOOKING_ID, -1L)
        if (bookingId == -1L || !sessionManager.isLoggedIn()) {
            finish()
            return
        }

        showMethods()

        binding.btnPayNow.setOnClickListener {
            startActivity(
                Intent(this, PaymentGatewayActivity::class.java)
                    .putExtra(PaymentGatewayActivity.EXTRA_BOOKING_ID, bookingId)
                    .putExtra(PaymentGatewayActivity.EXTRA_METHOD, selectedMethod.name)
            )
        }

        binding.btnCancelReservation.setOnClickListener {
            val booking = currentBooking ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Cancel Reservation")
                .setMessage("Cancel booking #${booking.bookingId} for ${booking.carTitle}?")
                .setPositiveButton("Yes, Cancel") { _, _ -> bookingViewModel.cancelBooking(booking) }
                .setNegativeButton("No", null)
                .show()
        }

        paymentViewModel.getBooking(bookingId).observe(this) { booking ->
            if (booking == null || booking.userId != sessionManager.getUserId()) {
                finish()
                return@observe
            }
            if (currentBooking == null) showCarPhoto(booking.carId)
            currentBooking = booking
            showBooking(booking)
        }
    }

    private fun showMethods() {
        binding.layoutMethods.showPaymentOptions(methodOptions, selectedMethod.ordinal) { index ->
            selectedMethod = PaymentMethod.entries[index]
            showMethods()
        }
    }

    private fun showCarPhoto(carId: Long) {
        carViewModel.getCarByIdLive(carId).observe(this) { car ->
            if (car != null) CarImageHelper.bindCarImage(binding.ivPaymentCar, car)
        }
    }

    private fun showBooking(booking: BookingEntity) {
        binding.tvPaymentCar.text = booking.carTitle
        binding.tvPaymentDetails.text = buildString {
            append("${booking.plateNo} • Booking #${booking.bookingId}\n")
            append("${dateFormat.format(Date(booking.pickupDateMillis))} → ")
            append(dateFormat.format(Date(booking.returnDateMillis)))
        }
        binding.tvPaymentBreakdown.text = buildString {
            append("${booking.totalDays} day(s) • ${booking.pickupLocation}")
            if (booking.promoCode.isNotEmpty()) append("\nPromo applied: ${booking.promoCode}")
        }
        val amount = sessionManager.formatMyrReference(booking.totalPriceMyr)
        binding.tvPaymentAmount.text = amount

        val canPay = booking.status == BookingEntity.STATUS_PENDING_PAYMENT
        binding.btnPayNow.isEnabled = canPay
        binding.btnPayNow.text = if (canPay) "Pay $amount" else "Payment Unavailable"
        binding.btnCancelReservation.visibility = if (canPay) View.VISIBLE else View.GONE

        when (booking.status) {
            BookingEntity.STATUS_PENDING_PAYMENT -> countdown.start(booking.paymentDeadlineMillis)
            BookingEntity.STATUS_CONFIRMED -> openReceipt(booking.bookingId)
            BookingEntity.STATUS_EXPIRED -> {
                countdown.stop()
                binding.tvPaymentTimer.text = "Payment time expired. The car has been released."
            }
            BookingEntity.STATUS_CANCELLED -> {
                Toast.makeText(this, "Reservation cancelled.", Toast.LENGTH_SHORT).show()
                finish()
            }
            else -> {
                countdown.stop()
                binding.tvPaymentTimer.text = "This booking no longer needs payment."
            }
        }
    }

    private fun openReceipt(bookingId: Long) {
        if (hasOpenedReceipt) return
        hasOpenedReceipt = true
        startActivity(
            Intent(this, ReceiptActivity::class.java)
                .putExtra(ReceiptActivity.EXTRA_BOOKING_ID, bookingId)
        )
        finish()
    }

    override fun onDestroy() {
        countdown.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BOOKING_ID = "extra_booking_id"
    }
}
