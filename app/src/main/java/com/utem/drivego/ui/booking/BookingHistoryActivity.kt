package com.utem.drivego.ui.booking

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingWithUser
import com.utem.drivego.data.local.entity.PaymentEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityBookingHistoryBinding
import com.utem.drivego.databinding.DialogBookingDetailBinding
import com.utem.drivego.databinding.DialogRateCarBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.auth.ProfileActivity
import com.utem.drivego.ui.car.AdminReportActivity
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.ui.payment.PaymentActivity
import com.utem.drivego.ui.payment.ReceiptActivity
import com.utem.drivego.viewmodel.BookingViewModel
import com.utem.drivego.worker.RentalReminderWorker
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Module 4 (Member 4): BookingHistoryActivity
 * - 3 Tabs: All / Renting / History + Date Sort (Newest / Oldest)
 * - Admin Summary Strip (Revenue, Active, Pending Return)
 * - Verified Customer Rating Dialog for COMPLETED bookings
 * - Rich Rental & Renter Detail Popup on card tap
 */
class BookingHistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBookingHistoryBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var bookingAdapter: BookingAdapter
    private val bookingViewModel: BookingViewModel by viewModels()

    private var allLoadedBookings: List<BookingWithUser> = emptyList()
    private var activeTab: FilterTab = FilterTab.ALL
    private var sortNewestFirst: Boolean = true

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    private enum class FilterTab { ALL, RENTING, HISTORY }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookingHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.headerBookings.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)

        val isAdmin = sessionManager.isAdmin()
        binding.tvBookingsTitle.text = if (isAdmin) {
            "All Customer Bookings (Admin)"
        } else {
            "My Bookings"
        }
        binding.layoutAdminSummaryCards.visibility = if (isAdmin) View.VISIBLE else View.GONE

        bookingAdapter = BookingAdapter(
            sessionManager = sessionManager,
            onCardClick = { item -> openBookingDetail(item) },
            onCustomerReturnClick = { booking ->
                AlertDialog.Builder(this)
                    .setTitle("Request Vehicle Return")
                    .setMessage(
                        "Submit return request for ${booking.carTitle} (${booking.plateNo})?\n\n" +
                                "An Admin will verify the vehicle condition and confirm your return."
                    )
                    .setPositiveButton("Submit Return") { _, _ ->
                        bookingViewModel.requestReturnCar(booking)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            },
            onAdminConfirmReturnClick = { booking ->
                AlertDialog.Builder(this)
                    .setTitle("Admin: Confirm Return")
                    .setMessage(
                        "Confirm ${booking.carTitle} (${booking.plateNo}) has been returned in good condition?\n\n" +
                                "This will mark booking #${booking.bookingId} as COMPLETED and set the car back to Available."
                    )
                    .setPositiveButton("Confirm Return") { _, _ ->
                        bookingViewModel.confirmReturnCar(booking)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            },
            onAdminRejectReturnClick = { booking ->
                AlertDialog.Builder(this)
                    .setTitle("Reject Return Request")
                    .setMessage(
                        "Reject return request for booking #${booking.bookingId} (${booking.carTitle}) and keep status ACTIVE?"
                    )
                    .setPositiveButton("Reject") { _, _ ->
                        bookingViewModel.rejectReturnCar(booking)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            },
            onCancelClick = { booking ->
                AlertDialog.Builder(this)
                    .setTitle("Cancel Booking")
                    .setMessage(
                        if (booking.status == BookingEntity.STATUS_CONFIRMED) {
                            "Cancel booking #${booking.bookingId} for ${booking.carTitle}? " +
                                    "The payment will be refunded in full."
                        } else {
                            "Cancel booking #${booking.bookingId} for ${booking.carTitle}?"
                        }
                    )
                    .setPositiveButton("Yes, Cancel") { _, _ ->
                        bookingViewModel.cancelBooking(booking)
                    }
                    .setNegativeButton("No", null)
                    .show()
            },
            onRateCarClick = { booking ->
                showRateCarDialog(booking)
            },
            onPayClick = { booking ->
                startActivity(
                    Intent(this, PaymentActivity::class.java)
                        .putExtra(PaymentActivity.EXTRA_BOOKING_ID, booking.bookingId)
                )
            },
            onReceiptClick = { booking -> openReceipt(booking.bookingId) },
            onConfirmPickupClick = { booking -> showConfirmPickupDialog(booking) }
        )

        binding.rvBookings.layoutManager = LinearLayoutManager(this)
        binding.rvBookings.adapter = bookingAdapter

        // Filter Tabs: All / Renting / History
        binding.chipGroupBookingFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            activeTab = when (checkedIds.firstOrNull()) {
                R.id.chipFilterActive -> FilterTab.RENTING
                R.id.chipFilterHistory -> FilterTab.HISTORY
                else -> FilterTab.ALL
            }
            applyFilterAndSort()
        }

        // Optional deep-link from Admin Dashboard "Pending Returns" card
        if (intent.getStringExtra(EXTRA_INITIAL_TAB) == TAB_RENTING) {
            binding.chipFilterActive.isChecked = true
            activeTab = FilterTab.RENTING
        }

        // Sort by Date toggle (Newest First / Oldest First)
        binding.btnSortDate.setOnClickListener {
            sortNewestFirst = !sortNewestFirst
            binding.btnSortDate.text = if (sortNewestFirst) "Date: Newest ↓" else "Date: Oldest ↑"
            applyFilterAndSort()
        }

        bookingViewModel.getBookingsWithUser(
            userId = sessionManager.getUserId(),
            isAdmin = isAdmin
        ).observe(this) { bookings ->
            allLoadedBookings = bookings
            updateTabCountsAndAdminSummary()
            applyFilterAndSort()
        }

        // Observe rated bookings so completed items toggle between "Rate Vehicle ★" and "Rated: ★ x.x"
        bookingViewModel.getRatedBookingsLive(
            userId = sessionManager.getUserId(),
            isAdmin = isAdmin
        ).observe(this) { ratedPairs ->
            bookingAdapter.updateRatedBookings(ratedPairs)
        }

        bookingViewModel.actionMessage.observe(this) { msg ->
            msg ?: return@observe
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            bookingViewModel.clearActionMessage()
        }

        binding.btnRunBgCheck.setOnClickListener {
            RentalReminderWorker.runImmediateCheck(this, isManual = true)
            Toast.makeText(
                this,
                "Background WorkManager task triggered! Check notifications.",
                Toast.LENGTH_SHORT
            ).show()
        }

        setupBottomNav()
    }

    override fun onResume() {
        super.onResume()
        bookingViewModel.releaseExpiredHolds()
    }

    private fun openReceipt(bookingId: Long) {
        startActivity(
            Intent(this, ReceiptActivity::class.java)
                .putExtra(ReceiptActivity.EXTRA_BOOKING_ID, bookingId)
        )
    }

    private fun showConfirmPickupDialog(booking: BookingEntity) {
        val customer = allLoadedBookings.firstOrNull { it.booking.bookingId == booking.bookingId } ?: return
        AlertDialog.Builder(this)
            .setTitle("Confirm Pickup")
            .setMessage(
                "Check the customer's driving licence before handing over the car.\n\n" +
                        "Name: ${customer.customerName}\n" +
                        "Licence: ${customer.customerLicense}\n" +
                        "Car: ${booking.carTitle} (${booking.plateNo})"
            )
            .setPositiveButton("Confirm Pickup") { _, _ ->
                bookingViewModel.confirmPickup(booking)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun isOngoing(status: String): Boolean =
        status == BookingEntity.STATUS_PENDING_PAYMENT ||
                status == BookingEntity.STATUS_CONFIRMED ||
                isCurrentlyRenting(status)

    private fun isCurrentlyRenting(status: String): Boolean =
        status == BookingEntity.STATUS_ACTIVE ||
                status == BookingEntity.STATUS_PENDING_RETURN ||
                status == BookingEntity.STATUS_OVERDUE

    private fun updateTabCountsAndAdminSummary() {
        val total = allLoadedBookings.size
        val renting = allLoadedBookings.count { isCurrentlyRenting(it.booking.status) }
        val ongoing = allLoadedBookings.count { isOngoing(it.booking.status) }
        val history = total - ongoing

        binding.chipFilterAll.text = "All ($total)"
        binding.chipFilterActive.text = "Ongoing ($ongoing)"
        binding.chipFilterHistory.text = "History ($history)"

        if (sessionManager.isAdmin()) {
            val pendingReturns =
                allLoadedBookings.count { it.booking.status == BookingEntity.STATUS_PENDING_RETURN }
            binding.tvAdminRentingCount.text = renting.toString()
            binding.tvAdminPendingReturnCount.text = pendingReturns.toString()
        }
    }

    private fun applyFilterAndSort() {
        val filtered = when (activeTab) {
            FilterTab.ALL -> allLoadedBookings
            FilterTab.RENTING -> allLoadedBookings.filter { isOngoing(it.booking.status) }
            FilterTab.HISTORY -> allLoadedBookings.filter { !isOngoing(it.booking.status) }
        }

        val sorted = if (sortNewestFirst) {
            filtered.sortedWith(
                compareByDescending<BookingWithUser> { it.booking.pickupDateMillis }
                    .thenByDescending { it.booking.createdAtMillis }
            )
        } else {
            filtered.sortedWith(
                compareBy<BookingWithUser> { it.booking.pickupDateMillis }
                    .thenBy { it.booking.createdAtMillis }
            )
        }

        bookingAdapter.submitList(sorted)
        binding.tvBookingCount.text = "Showing ${sorted.size} booking(s)"

        if (sorted.isEmpty()) {
            binding.tvEmptyBookings.visibility = View.VISIBLE
            binding.tvEmptyBookings.text = when (activeTab) {
                FilterTab.RENTING -> if (sessionManager.isAdmin()) {
                    "No ongoing bookings right now."
                } else {
                    "You have no ongoing bookings right now."
                }
                FilterTab.HISTORY -> "No completed or cancelled rental history yet."
                FilterTab.ALL -> "No bookings yet. Pick a car from Fleet!"
            }
        } else {
            binding.tvEmptyBookings.visibility = View.GONE
        }
    }

    private fun showRateCarDialog(booking: BookingEntity) {
        val dialogBinding = DialogRateCarBinding.inflate(layoutInflater)
        dialogBinding.tvRateCarTitle.text = "Rate ${booking.carTitle} (${booking.plateNo})"

        val ratingLabels = mapOf(
            1 to "1 / 5 Stars — Poor",
            2 to "2 / 5 Stars — Fair",
            3 to "3 / 5 Stars — Good",
            4 to "4 / 5 Stars — Very Good",
            5 to "5 / 5 Stars — Excellent"
        )

        dialogBinding.ratingBar.setOnRatingBarChangeListener { _, rating, _ ->
            val stars = rating.toInt().coerceIn(1, 5)
            dialogBinding.tvRatingLabel.text = ratingLabels[stars] ?: "$stars / 5 Stars"
        }

        AlertDialog.Builder(this)
            .setTitle("Rate Your Rental")
            .setView(dialogBinding.root)
            .setPositiveButton("Submit Review") { _, _ ->
                val rating = dialogBinding.ratingBar.rating.coerceAtLeast(1f)
                val comment = dialogBinding.etReviewComment.text?.toString() ?: ""
                bookingViewModel.submitReview(
                    booking = booking,
                    userId = sessionManager.getUserId(),
                    reviewerName = sessionManager.getUserName(),
                    rating = rating,
                    comment = comment
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openBookingDetail(item: BookingWithUser) {
        lifecycleScope.launch {
            val payment = bookingViewModel.getPayment(item.booking.bookingId)
            showBookingDetailDialog(item, payment)
        }
    }

    private fun showBookingDetailDialog(item: BookingWithUser, payment: PaymentEntity?) {
        val booking = item.booking
        val dialogBinding = DialogBookingDetailBinding.inflate(layoutInflater)

        dialogBinding.tvDetailCarTitle.text =
            "Booking #${booking.bookingId} • ${booking.carTitle} (${booking.plateNo})"

        val statusLabel = booking.status.replace("_", " ")
        dialogBinding.tvDetailStatus.text = statusLabel
        when (booking.status) {
            BookingEntity.STATUS_ACTIVE, BookingEntity.STATUS_CONFIRMED -> {
                dialogBinding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_available))
                dialogBinding.tvDetailStatus.background.setTint(ContextCompat.getColor(this, R.color.status_available_bg))
            }
            BookingEntity.STATUS_PENDING_RETURN, BookingEntity.STATUS_PENDING_PAYMENT -> {
                dialogBinding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_pending))
                dialogBinding.tvDetailStatus.background.setTint(ContextCompat.getColor(this, R.color.status_pending_bg))
            }
            BookingEntity.STATUS_OVERDUE -> {
                dialogBinding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_overdue))
                dialogBinding.tvDetailStatus.background.setTint(ContextCompat.getColor(this, R.color.status_rented_bg))
            }
            else -> {
                dialogBinding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_completed))
                dialogBinding.tvDetailStatus.background.setTint(ContextCompat.getColor(this, R.color.status_completed_bg))
            }
        }

        dialogBinding.tvDetailRenterInfo.text = buildString {
            append("Name: ${item.customerName}\n")
            append("Email: ${item.customerEmail}\n")
            append("Phone: ${item.customerPhone}\n")
            append("Driving License: ${item.customerLicense}")
        }

        val pickupStr = dateFormat.format(Date(booking.pickupDateMillis))
        val returnStr = dateFormat.format(Date(booking.returnDateMillis))
        val bookedAtStr = dateTimeFormat.format(Date(booking.createdAtMillis))

        dialogBinding.tvDetailScheduleInfo.text = buildString {
            append("Pickup Date: $pickupStr\n")
            append("Return Date: $returnStr\n")
            append("Duration: ${booking.totalDays} day(s)\n")
            append("Pickup Hub: ${booking.pickupLocation}\n")
            append("Booked On: $bookedAtStr")
        }

        val promoText = if (booking.promoCode.isNotEmpty()) booking.promoCode else "None"
        val inspectionStatus = if (booking.inspectionPassed) "Passed (5/5 Checked)" else "Pending"

        dialogBinding.tvDetailPaymentInspection.text = buildString {
            append("Total: ${sessionManager.formatPrice(booking.totalPriceMyr)}\n")
            if (payment != null) {
                append("Payment: ${payment.status} via ${payment.method}\n")
                append("Reference: ${payment.transactionRef}\n")
            } else {
                append("Payment: No payment record\n")
            }
            append("Promo Code: $promoText\n")
            append("Inspection: $inspectionStatus\n")
            append("Notes: ${booking.inspectionNotes}")
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Rental Details")
            .setView(dialogBinding.root)
            .setPositiveButton("Close", null)
        if (payment != null && booking.userId == sessionManager.getUserId()) {
            dialog.setNeutralButton("View Receipt") { _, _ -> openReceipt(booking.bookingId) }
        }
        dialog.show()
    }

    private fun setupBottomNav() {
        onBackPressedDispatcher.addCallback(this) {
            val intent = Intent(this@BookingHistoryActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }

        binding.bottomNav.menu.findItem(R.id.nav_report)?.isVisible = sessionManager.isAdmin()
        binding.bottomNav.selectedItemId = R.id.nav_bookings
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_bookings -> true
                R.id.nav_report -> {
                    if (sessionManager.isAdmin()) {
                        startActivity(Intent(this, AdminReportActivity::class.java))
                        finish()
                        true
                    } else {
                        false
                    }
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    finish()
                    true
                }
                else -> false
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val TAB_RENTING = "RENTING"
    }
}
