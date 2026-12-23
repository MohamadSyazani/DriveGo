package com.utem.drivego.ui.car

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityCarDetailBinding
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.auth.LoginActivity
import com.utem.drivego.ui.booking.BookingActivity
import com.utem.drivego.viewmodel.CarViewModel

/**
 * Module 2 (Member 2): CarDetailActivity
 * Displays full vehicle specifications, average star rating, verified customer reviews,
 * and booking entry (with Guest Mode login gate).
 */
class CarDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCarDetailBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var reviewAdapter: ReviewAdapter
    private val carViewModel: CarViewModel by viewModels()
    private var currentCar: CarEntity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCarDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnProceedBooking.applyNavBarBottomMargin()
        sessionManager = SessionManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val carId = intent.getLongExtra(EXTRA_CAR_ID, -1L)
        if (carId == -1L) {
            finish()
            return
        }

        reviewAdapter = ReviewAdapter()
        binding.rvReviews.layoutManager = LinearLayoutManager(this)
        binding.rvReviews.adapter = reviewAdapter

        carViewModel.getCarByIdLive(carId).observe(this) { car ->
            if (car == null) return@observe
            currentCar = car

            CarImageHelper.bindCarImage(binding.ivCarHero, car)
            binding.tvCarName.text = "${car.brand} ${car.model}"
            binding.tvPlateAndCategory.text = "${car.plateNo} • ${car.category}"
            binding.tvSpecsSummary.text =
                "Transmission: ${car.transmission}\nSeating Capacity: ${car.seats} Passengers\nFuel Type: ${car.fuelType}"
            binding.tvDescription.text = car.description
            updateDailyRateDisplay(car.pricePerDay)

            if (car.isAvailable) {
                binding.tvConvertedHint.text = "Status: Available for instant booking"
                binding.tvConvertedHint.setTextColor(ContextCompat.getColor(this, R.color.status_available))
                binding.btnProceedBooking.isEnabled = true
                binding.btnProceedBooking.text =
                    if (sessionManager.isLoggedIn()) "Book This Car" else "Sign In to Book This Car"
            } else {
                binding.tvConvertedHint.text = "Status: Currently Rented Out"
                binding.tvConvertedHint.setTextColor(ContextCompat.getColor(this, R.color.status_rented))
                binding.btnProceedBooking.isEnabled = false
                binding.btnProceedBooking.text = "Currently Unavailable"
            }
        }

        setupQuickCurrencyToggle()

        // Observe live average rating & customer reviews (Feature #5)
        carViewModel.getCarRatingSummaryLive(carId).observe(this) { summary ->
            if (summary != null && summary.reviewCount > 0) {
                val label = if (summary.reviewCount == 1) "review" else "reviews"
                binding.tvDetailRatingSummary.text =
                    String.format("★ %.1f • %d %s", summary.avgRating, summary.reviewCount, label)
            } else {
                binding.tvDetailRatingSummary.text = "★ No reviews yet"
            }
        }

        carViewModel.getReviewsByCarLive(carId).observe(this) { reviews ->
            reviewAdapter.submitList(reviews)
            binding.tvNoReviews.visibility = if (reviews.isEmpty()) View.VISIBLE else View.GONE
        }

        binding.btnProceedBooking.setOnClickListener {
            val car = currentCar ?: return@setOnClickListener
            if (!car.isAvailable) {
                Toast.makeText(this, "This car is already rented.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!sessionManager.isLoggedIn()) {
                Toast.makeText(
                    this,
                    "Please sign in or register to book ${car.brand} ${car.model}.",
                    Toast.LENGTH_LONG
                ).show()
                val loginIntent = Intent(this, LoginActivity::class.java).apply {
                    putExtra(LoginActivity.EXTRA_PENDING_CAR_ID, car.carId)
                }
                startActivity(loginIntent)
                return@setOnClickListener
            }

            val intent = Intent(this, BookingActivity::class.java).apply {
                putExtra(BookingActivity.EXTRA_CAR_ID, car.carId)
                putExtra(BookingActivity.EXTRA_CAR_TITLE, "${car.brand} ${car.model}")
                putExtra(BookingActivity.EXTRA_CAR_PLATE, car.plateNo)
                putExtra(BookingActivity.EXTRA_PRICE_PER_DAY, car.pricePerDay)
                putExtra(BookingActivity.EXTRA_FUEL_TYPE, car.fuelType)
            }
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        syncCurrencyChips()
        currentCar?.let { car ->
            updateDailyRateDisplay(car.pricePerDay)
            if (car.isAvailable) {
                binding.btnProceedBooking.text =
                    if (sessionManager.isLoggedIn()) "Book This Car" else "Sign In to Book This Car"
            }
        }
    }

    private fun setupQuickCurrencyToggle() {
        if (sessionManager.isAdmin()) {
            binding.chipGroupDetailCurrency.visibility = View.GONE
            return
        }
        binding.chipGroupDetailCurrency.visibility = View.VISIBLE
        syncCurrencyChips()

        binding.chipGroupDetailCurrency.setOnCheckedStateChangeListener { _, checkedIds ->
            val selected = when (checkedIds.firstOrNull()) {
                R.id.chipDetailUsd -> "USD"
                R.id.chipDetailSgd -> "SGD"
                else -> "MYR"
            }
            if (selected != sessionManager.getPreferredCurrency()) {
                sessionManager.setPreferredCurrency(selected)
                currentCar?.let { updateDailyRateDisplay(it.pricePerDay) }
            }
        }
    }

    private fun syncCurrencyChips() {
        if (sessionManager.isAdmin()) {
            binding.chipGroupDetailCurrency.visibility = View.GONE
            return
        }
        when (sessionManager.getEffectiveCurrency()) {
            "USD" -> binding.chipDetailUsd.isChecked = true
            "SGD" -> binding.chipDetailSgd.isChecked = true
            else -> binding.chipDetailMyr.isChecked = true
        }
    }

    private fun updateDailyRateDisplay(pricePerDayMyr: Double) {
        binding.tvDailyRate.text = "${sessionManager.formatPrice(pricePerDayMyr)} / day"
        if (sessionManager.getEffectiveCurrency() != "MYR") {
            binding.tvDetailMyrRef.visibility = View.VISIBLE
            binding.tvDetailMyrRef.text = "≈ ${sessionManager.formatMyrReference(pricePerDayMyr)}"
        } else {
            binding.tvDetailMyrRef.visibility = View.GONE
        }
    }

    companion object {
        const val EXTRA_CAR_ID = "extra_car_id"
    }
}
