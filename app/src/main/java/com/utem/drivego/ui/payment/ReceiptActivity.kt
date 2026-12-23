package com.utem.drivego.ui.payment

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.PaymentEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityReceiptBinding
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.viewmodel.PaymentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReceiptActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReceiptBinding
    private lateinit var sessionManager: SessionManager
    private val paymentViewModel: PaymentViewModel by viewModels()
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReceiptBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnReceiptDone.applyNavBarBottomMargin()
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnReceiptDone.setOnClickListener { finish() }

        sessionManager = SessionManager(this)
        val bookingId = intent.getLongExtra(EXTRA_BOOKING_ID, -1L)
        if (bookingId == -1L || !sessionManager.isLoggedIn()) {
            finish()
            return
        }

        paymentViewModel.getBooking(bookingId).observe(this) { booking ->
            if (booking == null || booking.userId != sessionManager.getUserId()) {
                finish()
                return@observe
            }
            showBooking(booking)
        }

        paymentViewModel.getPayment(bookingId).observe(this) { payment ->
            if (payment != null) showPayment(payment)
        }
    }

    private fun showBooking(booking: BookingEntity) {
        binding.tvReceiptCar.text = "${booking.carTitle} (${booking.plateNo})"
        binding.tvReceiptBookingId.text = "#${booking.bookingId}"
        binding.tvReceiptDays.text = "${booking.totalDays} day(s)"
        binding.tvReceiptPickup.text = dateFormat.format(Date(booking.pickupDateMillis))
        binding.tvReceiptReturn.text = dateFormat.format(Date(booking.returnDateMillis))
        binding.tvReceiptLocation.text = booking.pickupLocation

        val isReadyForPickup = booking.status == BookingEntity.STATUS_CONFIRMED
        binding.tvReceiptBadge.text = when (booking.status) {
            BookingEntity.STATUS_CONFIRMED -> "Ready for Pickup"
            BookingEntity.STATUS_ACTIVE -> "Car Collected"
            BookingEntity.STATUS_PENDING_RETURN -> "Return Requested"
            BookingEntity.STATUS_OVERDUE -> "Overdue"
            BookingEntity.STATUS_COMPLETED -> "Completed"
            else -> "Cancelled"
        }
        binding.tvReceiptHint.visibility = if (isReadyForPickup) View.VISIBLE else View.GONE
    }

    private fun showPayment(payment: PaymentEntity) {
        val isRefunded = payment.status == PaymentEntity.STATUS_REFUNDED
        binding.tvReceiptIcon.text = if (isRefunded) "↩" else "✓"
        binding.tvReceiptStatus.text = if (isRefunded) "Payment Refunded" else "Booking Confirmed!"
        binding.tvReceiptAmountLabel.text = if (isRefunded) "Refunded" else "Paid"
        binding.tvReceiptAmount.text = sessionManager.formatMyrReference(payment.amountMyr)
        binding.tvReceiptMethod.text = payment.method
        binding.tvReceiptRef.text = payment.transactionRef
        binding.tvReceiptPaidAt.text = dateTimeFormat.format(Date(payment.paidAtMillis))
    }

    companion object {
        const val EXTRA_BOOKING_ID = "extra_booking_id"
    }
}
