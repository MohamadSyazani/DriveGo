package com.utem.drivego.ui.booking

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingWithUser
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityBookingHistoryBinding
import com.utem.drivego.databinding.DialogBookingDetailBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.auth.ProfileActivity
import com.utem.drivego.ui.car.MainActivity
import com.utem.drivego.viewmodel.BookingViewModel
import com.utem.drivego.worker.RentalReminderWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Module 4 (Member 4): BookingHistoryActivity
 * Organized into 3 tabs for both Customer & Admin:
 * 1. All
 * 2. Currently Renting (ACTIVE, PENDING_RETURN, OVERDUE)
 * 3. History (COMPLETED, CANCELLED) — sortable by Date (Newest / Oldest)
 * Tapping any card opens a rich Rental & Renter Detail Pop-up Dialog.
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

        binding.tvBookingsTitle.text = if (sessionManager.isAdmin()) {
            "All Customer Bookings (Admin)"
        } else {
            "My Bookings"
        }

        bookingAdapter = BookingAdapter(
            sessionManager = sessionManager,
            onCardClick = { item -> showBookingDetailDialog(item) },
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
                    .setMessage("Cancel booking #${booking.bookingId} for ${booking.carTitle}?")
                    .setPositiveButton("Yes, Cancel") { _, _ ->
                        bookingViewModel.cancelBooking(booking)
                    }
                    .setNegativeButton("No", null)
                    .show()
            }
        )

        binding.rvBookings.layoutManager = LinearLayoutManager(this)
        binding.rvBookings.adapter = bookingAdapter

        // Filter Tabs: All / Currently Renting / History
        binding.chipGroupBookingFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            activeTab = when (checkedIds.firstOrNull()) {
                R.id.chipFilterActive -> FilterTab.RENTING
                R.id.chipFilterHistory -> FilterTab.HISTORY
                else -> FilterTab.ALL
            }
            applyFilterAndSort()
        }

        // Sort by Date toggle (Newest First / Oldest First)
        binding.btnSortDate.setOnClickListener {
            sortNewestFirst = !sortNewestFirst
            binding.btnSortDate.text = if (sortNewestFirst) "Date: Newest ↓" else "Date: Oldest ↑"
            applyFilterAndSort()
        }

        bookingViewModel.getBookingsWithUser(
            userId = sessionManager.getUserId(),
            isAdmin = sessionManager.isAdmin()
        ).observe(this) { bookings ->
            allLoadedBookings = bookings
            updateTabCounts()
            applyFilterAndSort()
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

    private fun isCurrentlyRenting(status: String): Boolean =
        status == BookingEntity.STATUS_ACTIVE ||
            status == BookingEntity.STATUS_PENDING_RETURN ||
            status == BookingEntity.STATUS_OVERDUE

    private fun updateTabCounts() {
        val total = allLoadedBookings.size
        val renting = allLoadedBookings.count { isCurrentlyRenting(it.booking.status) }
        val history = allLoadedBookings.count { !isCurrentlyRenting(it.booking.status) }

        binding.chipFilterAll.text = "All ($total)"
        binding.chipFilterActive.text = "Renting ($renting)"
        binding.chipFilterHistory.text = "History ($history)"
    }

    private fun applyFilterAndSort() {
        val filtered = when (activeTab) {
            FilterTab.ALL -> allLoadedBookings
            FilterTab.RENTING -> allLoadedBookings.filter { isCurrentlyRenting(it.booking.status) }
            FilterTab.HISTORY -> allLoadedBookings.filter { !isCurrentlyRenting(it.booking.status) }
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
                    "No cars are currently out on rent."
                } else {
                    "You are not renting any car right now."
                }
                FilterTab.HISTORY -> "No completed or cancelled rental history yet."
                FilterTab.ALL -> "No bookings yet. Pick a car from Fleet!"
            }
        } else {
            binding.tvEmptyBookings.visibility = View.GONE
        }
    }

    private fun showBookingDetailDialog(item: BookingWithUser) {
        val booking = item.booking
        val dialogBinding = DialogBookingDetailBinding.inflate(layoutInflater)

        dialogBinding.tvDetailCarTitle.text =
            "Booking #${booking.bookingId} • ${booking.carTitle} (${booking.plateNo})"

        val statusLabel = booking.status.replace("_", " ")
        dialogBinding.tvDetailStatus.text = statusLabel
        when (booking.status) {
            BookingEntity.STATUS_ACTIVE -> {
                dialogBinding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_available))
                dialogBinding.tvDetailStatus.background.setTint(ContextCompat.getColor(this, R.color.status_available_bg))
            }
            BookingEntity.STATUS_PENDING_RETURN -> {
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
            append("Total Paid: ${sessionManager.formatPrice(booking.totalPriceMyr)}\n")
            append("Promo Code: $promoText\n")
            append("Inspection: $inspectionStatus\n")
            append("Notes: ${booking.inspectionNotes}")
        }

        AlertDialog.Builder(this)
            .setTitle("Rental Details")
            .setView(dialogBinding.root)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_bookings
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                    true
                }
                R.id.nav_bookings -> true
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    finish()
                    true
                }
                else -> false
            }
        }
    }
}
