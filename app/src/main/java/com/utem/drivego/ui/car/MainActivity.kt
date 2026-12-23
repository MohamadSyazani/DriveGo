package com.utem.drivego.ui.car

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.recyclerview.widget.LinearLayoutManager
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityMainBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.auth.LoginActivity
import com.utem.drivego.ui.auth.ProfileActivity
import com.utem.drivego.ui.booking.BookingHistoryActivity
import com.utem.drivego.viewmodel.BookingViewModel
import com.utem.drivego.viewmodel.CarViewModel

/**
 * Module 2 (Member 2): MainActivity
 * - Guest & Customer: Promotions Showcase (1x per-account limit) + Live Fleet with Star Ratings
 * - Admin: Admin Summary Dashboard (Revenue, Fleet Availability, Pending Returns, Fleet Rating)
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var carAdapter: CarAdapter
    private lateinit var promoAdapter: PromoAdapter
    private val carViewModel: CarViewModel by viewModels()
    private val bookingViewModel: BookingViewModel by viewModels()

    private var usedPromoLiveData: LiveData<List<String>>? = null
    private var observedUserId: Long = -1L
    private var usedPromoCodes: Set<String> = emptySet()

    private var cachedRevenueMyr: Double = 0.0
    private var cachedPendingReturns: Int = 0

    private val usedPromoObserver = Observer<List<String>> { codes ->
        usedPromoCodes = codes.map { it.uppercase() }.toSet()

        val claimed = sessionManager.getClaimedPromoCode()
        if (claimed.isNotEmpty() && usedPromoCodes.contains(claimed.uppercase())) {
            sessionManager.clearClaimedPromoCode()
            Toast.makeText(
                this,
                "Promo $claimed has already been used on this account (1x limit).",
                Toast.LENGTH_LONG
            ).show()
        }

        promoAdapter.updatePromoStates(sessionManager.getClaimedPromoCode(), usedPromoCodes)
        updatePromoHint()
    }

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.headerContainer.applyStatusBarTopPadding()

        sessionManager = SessionManager(this)
        askNotificationPermissionIfNeeded()

        binding.btnHeaderSignIn.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
        }

        binding.fabManageCars.setOnClickListener {
            startActivity(Intent(this, AdminManageCarActivity::class.java))
        }

        // Tapping Admin Pending Returns card jumps straight to Bookings -> Renting tab
        binding.cardDashPending.setOnClickListener {
            val intent = Intent(this, BookingHistoryActivity::class.java).apply {
                putExtra(BookingHistoryActivity.EXTRA_INITIAL_TAB, BookingHistoryActivity.TAB_RENTING)
            }
            startActivity(intent)
            finish()
        }

        // Promotions Carousel (Guest & Customer)
        promoAdapter = PromoAdapter(
            deals = PromoAdapter.defaultDeals(),
            claimedCode = sessionManager.getClaimedPromoCode(),
            usedCodes = usedPromoCodes,
            onClaimClick = { deal, isAlreadyUsed ->
                if (isAlreadyUsed) {
                    Toast.makeText(
                        this,
                        "Promo ${deal.code} has already been used on this account (1x per account).",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@PromoAdapter
                }

                sessionManager.setClaimedPromoCode(deal.code)
                promoAdapter.updatePromoStates(deal.code, usedPromoCodes)
                updatePromoHint()

                if (!sessionManager.isLoggedIn()) {
                    Toast.makeText(
                        this,
                        "Sign in or register to claim promo ${deal.code}!",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(Intent(this, LoginActivity::class.java))
                } else {
                    Toast.makeText(
                        this,
                        "Promo ${deal.code} claimed! Auto-applied at booking.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
        binding.rvPromos.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvPromos.adapter = promoAdapter

        // Fleet Car List
        carAdapter = CarAdapter(
            sessionManager = sessionManager,
            onCarClick = { car ->
                val intent = Intent(this, CarDetailActivity::class.java).apply {
                    putExtra(CarDetailActivity.EXTRA_CAR_ID, car.carId)
                }
                startActivity(intent)
            }
        )
        binding.rvCars.layoutManager = LinearLayoutManager(this)
        binding.rvCars.adapter = carAdapter

        carViewModel.filteredCars.observe(this) { cars ->
            carAdapter.submitList(cars)
            binding.tvEmptyCars.visibility = if (cars.isEmpty()) View.VISIBLE else View.GONE
        }

        // Observe live car ratings (Feature #5) & overall Admin Fleet Rating (Feature #3)
        carViewModel.allCarRatingSummaries.observe(this) { summaries ->
            carAdapter.updateRatings(summaries)
            val totalReviews = summaries.sumOf { it.reviewCount }
            if (totalReviews > 0) {
                val weightedSum = summaries.sumOf { it.avgRating * it.reviewCount }
                val overallAvg = weightedSum / totalReviews
                binding.tvDashRating.text = String.format("★ %.1f (%d)", overallAvg, totalReviews)
            } else {
                binding.tvDashRating.text = "★ No reviews yet"
            }
        }

        // Admin Dashboard: Fleet Availability (Feature #3)
        carViewModel.allCars.observe(this) { cars ->
            val available = cars.count { it.isAvailable }
            val rented = cars.size - available
            binding.tvDashFleet.text = "$available Available • $rented Rented"
        }

        // Admin Dashboard: Revenue & Pending Returns (Feature #3)
        carViewModel.allBookingsForStats.observe(this) { bookings ->
            cachedRevenueMyr = bookings
                .filter { BookingEntity.countsAsRevenue(it.status) }
                .sumOf { it.totalPriceMyr }
            cachedPendingReturns = bookings.count { it.status == BookingEntity.STATUS_PENDING_RETURN }
            updateAdminRevenueUi()
        }

        // Silently refresh live currency exchange rates via Retrofit API
        carViewModel.currencySummary.observe(this) {
            carAdapter.notifyDataSetChanged()
            updateAdminRevenueUi()
        }
        carViewModel.weatherSummary.observe(this) { summary ->
            binding.tvWeather.text = summary
        }
        carViewModel.refreshLiveApis()

        // Search input
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                carViewModel.setSearchQuery(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        // Category Filter Chips
        binding.chipGroupCategory.setOnCheckedStateChangeListener { _, checkedIds ->
            val category = when (checkedIds.firstOrNull()) {
                R.id.chipCompact -> "Compact"
                R.id.chipSedan -> "Sedan"
                R.id.chipSuv -> "SUV"
                R.id.chipMpv -> "MPV"
                else -> "All"
            }
            carViewModel.setCategory(category)
        }

        setupBottomNav()
        refreshSessionUi()
    }

    override fun onResume() {
        super.onResume()
        carViewModel.releaseExpiredHolds()
        refreshSessionUi()
        carAdapter.notifyDataSetChanged()
        updateAdminRevenueUi()
    }

    private fun updateAdminRevenueUi() {
        binding.tvDashRevenue.text = sessionManager.formatPrice(cachedRevenueMyr)
        binding.tvDashPending.text = if (cachedPendingReturns == 1) {
            "1 awaiting approval"
        } else {
            "$cachedPendingReturns awaiting approval"
        }
    }

    private fun refreshSessionUi() {
        if (sessionManager.isLoggedIn()) {
            binding.tvGreeting.text = "Hello, ${sessionManager.getUserName()}!"
            binding.btnHeaderSignIn.visibility = View.GONE
            val isAdmin = sessionManager.isAdmin()
            binding.fabManageCars.visibility = if (isAdmin) View.VISIBLE else View.GONE
            binding.layoutPromotionsSection.visibility = if (isAdmin) View.GONE else View.VISIBLE
            binding.layoutAdminDashboard.visibility = if (isAdmin) View.VISIBLE else View.GONE

            if (!isAdmin) {
                attachUsedPromoObserver(sessionManager.getUserId())
            } else {
                detachUsedPromoObserver()
            }
        } else {
            binding.tvGreeting.text = "Welcome to DriveGo!"
            binding.btnHeaderSignIn.visibility = View.VISIBLE
            binding.fabManageCars.visibility = View.GONE
            binding.layoutPromotionsSection.visibility = View.VISIBLE
            binding.layoutAdminDashboard.visibility = View.GONE
            detachUsedPromoObserver()
        }

        promoAdapter.updatePromoStates(sessionManager.getClaimedPromoCode(), usedPromoCodes)
        updatePromoHint()
        binding.bottomNav.selectedItemId = R.id.nav_home
    }

    private fun attachUsedPromoObserver(userId: Long) {
        if (observedUserId == userId && usedPromoLiveData != null) return
        detachUsedPromoObserver()
        observedUserId = userId
        usedPromoLiveData = bookingViewModel.getUsedPromoCodes(userId).also {
            it.observe(this, usedPromoObserver)
        }
    }

    private fun detachUsedPromoObserver() {
        usedPromoLiveData?.removeObserver(usedPromoObserver)
        usedPromoLiveData = null
        observedUserId = -1L
        usedPromoCodes = emptySet()
    }

    private fun updatePromoHint() {
        val claimed = sessionManager.getClaimedPromoCode()
        binding.tvActivePromoHint.text = if (claimed.isNotEmpty()) {
            "Active: $claimed ✓"
        } else {
            "Swipe for more →"
        }
    }

    private fun askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_home
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_bookings -> {
                    if (!sessionManager.isLoggedIn()) {
                        Toast.makeText(
                            this,
                            "Please sign in to view your bookings.",
                            Toast.LENGTH_SHORT
                        ).show()
                        startActivity(Intent(this, LoginActivity::class.java))
                        false
                    } else {
                        startActivity(Intent(this, BookingHistoryActivity::class.java))
                        finish()
                        true
                    }
                }
                R.id.nav_profile -> {
                    if (!sessionManager.isLoggedIn()) {
                        Toast.makeText(
                            this,
                            "Please sign in or register to access your profile.",
                            Toast.LENGTH_SHORT
                        ).show()
                        startActivity(Intent(this, LoginActivity::class.java))
                        false
                    } else {
                        startActivity(Intent(this, ProfileActivity::class.java))
                        finish()
                        true
                    }
                }
                else -> false
            }
        }
    }
}
