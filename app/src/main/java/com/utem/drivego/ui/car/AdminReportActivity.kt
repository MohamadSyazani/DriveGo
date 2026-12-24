package com.utem.drivego.ui.car

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.annotation.ColorRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.local.entity.CarRatingSummary
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityAdminReportBinding
import com.utem.drivego.databinding.DialogReportBarChartBinding
import com.utem.drivego.databinding.ItemReportBarBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.auth.ProfileActivity
import com.utem.drivego.ui.booking.BookingHistoryActivity
import com.utem.drivego.viewmodel.CarViewModel
import kotlin.math.roundToInt

/**
 * Module 5 (Member 5): AdminReportActivity
 * Dedicated management reporting page for Admin:
 * 1. Overview Summary (Total Revenue, Total Bookings breakdown, Fleet Availability, Overall Rating)
 * 2. Top Vehicle Insights (Most Rented, Longest Rented, Most Popular Category, Top Rated)
 *    - Tapping each insight opens a full horizontal bar-chart comparison dialog!
 */
class AdminReportActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminReportBinding
    private lateinit var sessionManager: SessionManager
    private val carViewModel: CarViewModel by viewModels()

    private var cachedCars: List<CarEntity> = emptyList()
    private var cachedBookings: List<BookingEntity> = emptyList()
    private var cachedRatings: List<CarRatingSummary> = emptyList()

    private data class BarChartEntry(
        val label: String,
        val valueText: String,
        val value: Double
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminReportBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.headerReport.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)
        if (!sessionManager.isAdmin()) {
            Toast.makeText(this, "Admin access required.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.rowMostRented.setOnClickListener { showMostRentedChart() }
        binding.rowLongestRented.setOnClickListener { showLongestRentedChart() }
        binding.rowPopularCategory.setOnClickListener { showPopularCategoryChart() }
        binding.rowTopRated.setOnClickListener { showTopRatedChart() }

        carViewModel.allCars.observe(this) { cars ->
            cachedCars = cars
            renderReport()
        }

        carViewModel.allBookingsForStats.observe(this) { bookings ->
            cachedBookings = bookings
            renderReport()
        }

        carViewModel.allCarRatingSummaries.observe(this) { summaries ->
            cachedRatings = summaries
            renderReport()
        }

        setupBottomNav()
    }

    override fun onResume() {
        super.onResume()
        carViewModel.releaseExpiredHolds()
    }

    private fun getValidBookings(): List<BookingEntity> =
        cachedBookings.filter { BookingEntity.countsAsRevenue(it.status) }

    private fun renderReport() {
        val carsById = cachedCars.associateBy { it.carId }

        // --- Section 1: Overview Summary ---
        val validBookings = getValidBookings()
        val totalRevenueMyr = validBookings.sumOf { it.totalPriceMyr }
        binding.tvReportRevenue.text = sessionManager.formatPrice(totalRevenueMyr)

        val totalBookings = cachedBookings.size
        val completedCount = cachedBookings.count { it.status == BookingEntity.STATUS_COMPLETED }
        val ongoingCount = cachedBookings.count {
            it.status == BookingEntity.STATUS_PENDING_PAYMENT ||
                it.status == BookingEntity.STATUS_CONFIRMED ||
                it.status == BookingEntity.STATUS_ACTIVE ||
                it.status == BookingEntity.STATUS_PENDING_RETURN ||
                it.status == BookingEntity.STATUS_OVERDUE
        }
        val closedOtherCount = totalBookings - completedCount - ongoingCount

        binding.tvReportTotalBookings.text = totalBookings.toString()
        binding.tvReportBookingBreakdown.text =
            "$completedCount Completed • $ongoingCount Ongoing • $closedOtherCount Cancelled/Exp"

        val availableCars = cachedCars.count { it.isAvailable }
        val rentedCars = cachedCars.size - availableCars
        binding.tvReportFleetStatus.text = "$availableCars Available • $rentedCars Rented"

        val totalReviews = cachedRatings.sumOf { it.reviewCount }
        if (totalReviews > 0) {
            val weightedSum = cachedRatings.sumOf { it.avgRating * it.reviewCount }
            val overallAvg = weightedSum / totalReviews
            val reviewLabel = if (totalReviews == 1) "review" else "reviews"
            binding.tvReportFleetRating.text =
                String.format("★ %.1f (%d %s)", overallAvg, totalReviews, reviewLabel)
        } else {
            binding.tvReportFleetRating.text = "★ No reviews yet"
        }

        // --- Section 2: Top Vehicle Insights ---
        if (validBookings.isEmpty()) {
            binding.tvInsightMostRented.text = "No rental data yet"
            binding.tvInsightMostRentedMeta.text = "Complete a paid booking to see top vehicles"
            binding.tvInsightLongestRented.text = "No rental data yet"
            binding.tvInsightLongestRentedMeta.text = "Highest total rental days accumulated"
            binding.tvInsightPopularCategory.text = "No rental data yet"
            binding.tvInsightPopularCategoryMeta.text = "Most booked vehicle category"
        } else {
            val groupedByCar = validBookings.groupBy { it.carId }

            // 1. Most Rented Car
            val mostRentedEntry = groupedByCar.maxWithOrNull(
                compareBy<Map.Entry<Long, List<BookingEntity>>> { it.value.size }
                    .thenBy { entry -> entry.value.sumOf { it.totalDays } }
            )
            if (mostRentedEntry != null) {
                val car = carsById[mostRentedEntry.key]
                val title = car?.let { "${it.brand} ${it.model} (${it.plateNo})" }
                    ?: mostRentedEntry.value.first().let { "${it.carTitle} (${it.plateNo})" }
                val count = mostRentedEntry.value.size
                val tripWord = if (count == 1) "booking" else "bookings"
                binding.tvInsightMostRented.text = title
                binding.tvInsightMostRentedMeta.text = "$count $tripWord total"
            }

            // 2. Longest Rented Car
            val longestRentedEntry = groupedByCar.maxWithOrNull(
                compareBy<Map.Entry<Long, List<BookingEntity>>> { entry ->
                    entry.value.sumOf { it.totalDays }
                }.thenBy { it.value.size }
            )
            if (longestRentedEntry != null) {
                val car = carsById[longestRentedEntry.key]
                val title = car?.let { "${it.brand} ${it.model} (${it.plateNo})" }
                    ?: longestRentedEntry.value.first().let { "${it.carTitle} (${it.plateNo})" }
                val totalDays = longestRentedEntry.value.sumOf { it.totalDays }
                val maxSingleTrip = longestRentedEntry.value.maxOf { it.totalDays }
                val dayWord = if (totalDays == 1) "day" else "days"
                binding.tvInsightLongestRented.text = title
                binding.tvInsightLongestRentedMeta.text =
                    "$totalDays $dayWord total (longest single trip: $maxSingleTrip day(s))"
            }

            // 3. Most Popular Category
            val categoryCounts = validBookings
                .mapNotNull { booking -> carsById[booking.carId]?.category }
                .groupingBy { it }
                .eachCount()
            val topCategory = categoryCounts.maxByOrNull { it.value }
            if (topCategory != null) {
                val pct = ((topCategory.value * 100.0) / validBookings.size).roundToInt()
                val tripWord = if (topCategory.value == 1) "booking" else "bookings"
                binding.tvInsightPopularCategory.text = topCategory.key
                binding.tvInsightPopularCategoryMeta.text =
                    "${topCategory.value} $tripWord ($pct% of all paid bookings)"
            } else {
                binding.tvInsightPopularCategory.text = "No category data"
                binding.tvInsightPopularCategoryMeta.text = "Vehicle category unavailable"
            }
        }

        // 4. Top Rated Car
        val topRated = cachedRatings
            .filter { it.reviewCount > 0 }
            .maxWithOrNull(
                compareBy<CarRatingSummary> { it.avgRating }
                    .thenBy { it.reviewCount }
            )
        if (topRated != null) {
            val car = carsById[topRated.carId]
            val title = car?.let { "${it.brand} ${it.model} (${it.plateNo})" } ?: "Vehicle #${topRated.carId}"
            val reviewWord = if (topRated.reviewCount == 1) "review" else "reviews"
            binding.tvInsightTopRated.text = title
            binding.tvInsightTopRatedMeta.text =
                String.format("★ %.1f average rating (%d %s)", topRated.avgRating, topRated.reviewCount, reviewWord)
        } else {
            binding.tvInsightTopRated.text = "No reviews yet"
            binding.tvInsightTopRatedMeta.text = "Waiting for verified customer ratings"
        }
    }

    // --- Interactive Bar Chart Popups ---

    private fun showMostRentedChart() {
        val validBookings = getValidBookings()
        val bookingsByCar = validBookings.groupBy { it.carId }

        val entries = cachedCars.map { car ->
            val count = bookingsByCar[car.carId]?.size ?: 0
            val word = if (count == 1) "booking" else "bookings"
            BarChartEntry(
                label = "${car.brand} ${car.model}",
                valueText = "$count $word",
                value = count.toDouble()
            )
        }.sortedWith(compareByDescending<BarChartEntry> { it.value }.thenBy { it.label })

        val maxCount = (entries.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
        showBarChartDialog(
            title = "Most Rented Cars",
            subtitle = "Total paid bookings across all ${cachedCars.size} vehicles",
            entries = entries,
            maxValue = maxCount,
            barColorRes = R.color.primary
        )
    }

    private fun showLongestRentedChart() {
        val validBookings = getValidBookings()
        val bookingsByCar = validBookings.groupBy { it.carId }

        val entries = cachedCars.map { car ->
            val carBookings = bookingsByCar[car.carId].orEmpty()
            val totalDays = carBookings.sumOf { it.totalDays }
            val maxSingle = carBookings.maxOfOrNull { it.totalDays } ?: 0
            val labelText = when {
                totalDays == 0 -> "0 days"
                carBookings.size > 1 -> "$totalDays days (max ${maxSingle}d)"
                totalDays == 1 -> "1 day"
                else -> "$totalDays days"
            }
            BarChartEntry(
                label = "${car.brand} ${car.model}",
                valueText = labelText,
                value = totalDays.toDouble()
            )
        }.sortedWith(compareByDescending<BarChartEntry> { it.value }.thenBy { it.label })

        val maxDays = (entries.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
        showBarChartDialog(
            title = "Longest Rented Cars",
            subtitle = "Cumulative rental duration (days) across all ${cachedCars.size} vehicles",
            entries = entries,
            maxValue = maxDays,
            barColorRes = R.color.secondary
        )
    }

    private fun showPopularCategoryChart() {
        val validBookings = getValidBookings()
        val carsById = cachedCars.associateBy { it.carId }

        val allCategories = linkedSetOf("Compact", "Sedan", "SUV", "MPV").apply {
            cachedCars.forEach { add(it.category) }
        }
        val countsByCat = validBookings
            .mapNotNull { carsById[it.carId]?.category }
            .groupingBy { it }
            .eachCount()

        val totalValid = validBookings.size
        val entries = allCategories.map { category ->
            val count = countsByCat[category] ?: 0
            val pct = if (totalValid > 0) ((count * 100.0) / totalValid).roundToInt() else 0
            val word = if (count == 1) "booking" else "bookings"
            val valueStr = if (totalValid > 0) "$count $word ($pct%)" else "0 bookings"
            BarChartEntry(
                label = category,
                valueText = valueStr,
                value = count.toDouble()
            )
        }.sortedWith(compareByDescending<BarChartEntry> { it.value }.thenBy { it.label })

        val maxCount = (entries.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
        showBarChartDialog(
            title = "Bookings by Category",
            subtitle = "Paid booking count & share across all vehicle categories",
            entries = entries,
            maxValue = maxCount,
            barColorRes = R.color.status_available
        )
    }

    private fun showTopRatedChart() {
        val ratingsByCar = cachedRatings.associateBy { it.carId }

        val entries = cachedCars.map { car ->
            val summary = ratingsByCar[car.carId]
            if (summary != null && summary.reviewCount > 0) {
                BarChartEntry(
                    label = "${car.brand} ${car.model}",
                    valueText = String.format("★ %.1f (%d)", summary.avgRating, summary.reviewCount),
                    value = summary.avgRating
                )
            } else {
                BarChartEntry(
                    label = "${car.brand} ${car.model}",
                    valueText = "No reviews",
                    value = 0.0
                )
            }
        }.sortedWith(compareByDescending<BarChartEntry> { it.value }.thenBy { it.label })

        showBarChartDialog(
            title = "Vehicle Average Ratings",
            subtitle = "Customer star ratings (out of 5.0) across all ${cachedCars.size} vehicles",
            entries = entries,
            maxValue = 5.0,
            barColorRes = R.color.accent
        )
    }

    private fun showBarChartDialog(
        title: String,
        subtitle: String,
        entries: List<BarChartEntry>,
        maxValue: Double,
        @ColorRes barColorRes: Int
    ) {
        val dialogBinding = DialogReportBarChartBinding.inflate(layoutInflater)
        dialogBinding.tvChartSubtitle.text = subtitle

        val indicatorColor = ContextCompat.getColor(this, barColorRes)
        val mutedColor = ContextCompat.getColor(this, R.color.text_secondary)

        entries.forEach { entry ->
            val barBinding = ItemReportBarBinding.inflate(
                layoutInflater,
                dialogBinding.containerBars,
                false
            )
            barBinding.tvBarLabel.text = entry.label
            barBinding.tvBarValue.text = entry.valueText
            barBinding.tvBarValue.setTextColor(if (entry.value > 0.0) indicatorColor else mutedColor)

            val progress = ((entry.value / maxValue) * 1000.0).roundToInt().coerceIn(0, 1000)
            barBinding.progressBarMetric.setIndicatorColor(indicatorColor)
            barBinding.progressBarMetric.progress = progress

            dialogBinding.containerBars.addView(barBinding.root)
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(dialogBinding.root)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun setupBottomNav() {
        onBackPressedDispatcher.addCallback(this) {
            val intent = Intent(this@AdminReportActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }

        binding.bottomNav.menu.findItem(R.id.nav_report)?.isVisible = true
        binding.bottomNav.selectedItemId = R.id.nav_report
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
                R.id.nav_report -> true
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
