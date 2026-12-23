package com.utem.drivego.data.repository

import androidx.lifecycle.LiveData
import androidx.room.withTransaction
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingRatingPair
import com.utem.drivego.data.local.entity.BookingWithUser
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.local.entity.CarRatingSummary
import com.utem.drivego.data.local.entity.PaymentEntity
import com.utem.drivego.data.local.entity.ReviewEntity
import com.utem.drivego.data.local.entity.UserEntity
import com.utem.drivego.data.remote.CurrentWeather
import com.utem.drivego.data.remote.ExchangeRateResponse
import com.utem.drivego.data.remote.RetrofitClient
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CarRentalRepository(private val database: AppDatabase) {

    private val userDao = database.userDao()
    private val carDao = database.carDao()
    private val bookingDao = database.bookingDao()
    private val reviewDao = database.reviewDao()
    private val paymentDao = database.paymentDao()
    private val secureRandom = SecureRandom()

    // --- User Operations ---
    suspend fun login(email: String, password: String): UserEntity? =
        userDao.login(email.trim(), password)

    suspend fun registerUser(user: UserEntity): Result<Long> {
        val existing = userDao.getUserByEmail(user.email.trim())
        if (existing != null) {
            return Result.failure(IllegalArgumentException("Email is already registered."))
        }
        val id = userDao.insertUser(user.copy(email = user.email.trim()))
        return Result.success(id)
    }

    fun getUserByIdLive(userId: Long): LiveData<UserEntity?> = userDao.getUserByIdLive(userId)

    suspend fun getUserById(userId: Long): UserEntity? = userDao.getUserById(userId)

    suspend fun updateUser(user: UserEntity) = userDao.updateUser(user)

    // --- Car Operations ---
    fun getAllCarsLive(): LiveData<List<CarEntity>> = carDao.getAllCarsLive()

    fun getCarsByCategoryLive(category: String): LiveData<List<CarEntity>> =
        carDao.getCarsByCategoryLive(category)

    fun searchCarsLive(query: String): LiveData<List<CarEntity>> =
        carDao.searchCarsLive(query)

    fun searchCarsByCategoryLive(category: String, query: String): LiveData<List<CarEntity>> =
        carDao.searchCarsByCategoryLive(category, query)

    fun getCarByIdLive(carId: Long): LiveData<CarEntity?> = carDao.getCarByIdLive(carId)

    suspend fun getCarById(carId: Long): CarEntity? = carDao.getCarById(carId)

    suspend fun insertCar(car: CarEntity): Long = carDao.insertCar(car)

    suspend fun updateCar(car: CarEntity) = carDao.updateCar(car)

    suspend fun deleteCar(car: CarEntity): Boolean = database.withTransaction {
        if (bookingDao.countBookingsForCar(car.carId) > 0) {
            false
        } else {
            carDao.deleteCar(car)
            true
        }
    }

    suspend fun updateCarAvailability(carId: Long, isAvailable: Boolean) =
        carDao.updateCarAvailability(carId, isAvailable)

    // --- Booking Operations ---
    fun getBookingsByUserLive(userId: Long): LiveData<List<BookingEntity>> =
        bookingDao.getBookingsByUserLive(userId)

    fun getAllBookingsLive(): LiveData<List<BookingEntity>> =
        bookingDao.getAllBookingsLive()

    fun getBookingsWithUserByUserLive(userId: Long): LiveData<List<BookingWithUser>> =
        bookingDao.getBookingsWithUserByUserLive(userId)

    fun getAllBookingsWithUserLive(): LiveData<List<BookingWithUser>> =
        bookingDao.getAllBookingsWithUserLive()

    fun getBookingByIdLive(bookingId: Long): LiveData<BookingEntity?> =
        bookingDao.getBookingByIdLive(bookingId)

    suspend fun createBooking(booking: BookingEntity): Long? = database.withTransaction {
        releaseExpiredHolds()
        val car = carDao.getCarById(booking.carId)
        val isFree = car != null && car.isAvailable &&
                bookingDao.countOpenBookingsForCar(booking.carId) == 0
        if (isFree) {
            val bookingId = bookingDao.insertBooking(
                booking.copy(
                    status = BookingEntity.STATUS_PENDING_PAYMENT,
                    paymentDeadlineMillis = System.currentTimeMillis() + BookingEntity.PAYMENT_HOLD_MILLIS
                )
            )
            carDao.updateCarAvailability(booking.carId, false)
            bookingId
        } else {
            null
        }
    }

    suspend fun requestReturn(booking: BookingEntity) {
        bookingDao.updateBookingStatus(booking.bookingId, BookingEntity.STATUS_PENDING_RETURN)
    }

    suspend fun rejectReturn(booking: BookingEntity) {
        bookingDao.updateBookingStatus(booking.bookingId, BookingEntity.STATUS_ACTIVE)
    }

    suspend fun completeBooking(booking: BookingEntity) {
        bookingDao.updateBookingStatus(booking.bookingId, BookingEntity.STATUS_COMPLETED)
        carDao.updateCarAvailability(booking.carId, true)
    }

    suspend fun cancelBooking(bookingId: Long): CancelResult = database.withTransaction {
        val booking = bookingDao.getBookingById(bookingId)
        val canCancel = booking != null &&
                (booking.status == BookingEntity.STATUS_PENDING_PAYMENT ||
                        booking.status == BookingEntity.STATUS_CONFIRMED)
        if (booking == null || !canCancel) {
            CancelResult.NOT_ALLOWED
        } else {
            val refundedRows = paymentDao.refundPayment(bookingId)
            closeBookingAndReleaseCar(booking, BookingEntity.STATUS_CANCELLED)
            if (refundedRows > 0) CancelResult.REFUNDED else CancelResult.CANCELLED
        }
    }

    fun getPaymentByBookingLive(bookingId: Long): LiveData<PaymentEntity?> =
        paymentDao.getPaymentByBookingLive(bookingId)

    suspend fun getPaymentByBooking(bookingId: Long): PaymentEntity? =
        paymentDao.getPaymentByBooking(bookingId)

    suspend fun completePayment(bookingId: Long, userId: Long, method: String): PaymentResult =
        database.withTransaction {
            val booking = bookingDao.getBookingById(bookingId)
            when {
                booking == null || booking.userId != userId -> PaymentResult.NOT_ALLOWED
                paymentDao.getPaymentByBooking(bookingId) != null -> PaymentResult.ALREADY_PAID
                booking.status == BookingEntity.STATUS_EXPIRED -> PaymentResult.EXPIRED
                booking.status != BookingEntity.STATUS_PENDING_PAYMENT -> PaymentResult.NOT_ALLOWED
                booking.paymentDeadlineMillis <= System.currentTimeMillis() -> {
                    closeBookingAndReleaseCar(booking, BookingEntity.STATUS_EXPIRED)
                    PaymentResult.EXPIRED
                }
                else -> {
                    paymentDao.insertPayment(
                        PaymentEntity(
                            bookingId = bookingId,
                            method = method,
                            transactionRef = newTransactionRef(),
                            amountMyr = booking.totalPriceMyr
                        )
                    )
                    bookingDao.confirmPaidBooking(bookingId)
                    PaymentResult.SUCCESS
                }
            }
        }

    suspend fun confirmPickup(bookingId: Long): Boolean =
        database.withTransaction {
            val booking = bookingDao.getBookingById(bookingId)
            val isValid = booking?.status == BookingEntity.STATUS_CONFIRMED
            if (isValid) {
                bookingDao.updateBookingStatus(bookingId, BookingEntity.STATUS_ACTIVE)
            }
            isValid
        }

    suspend fun releaseExpiredHolds() {
        database.withTransaction {
            bookingDao.getExpiredHolds(System.currentTimeMillis()).forEach { booking ->
                closeBookingAndReleaseCar(booking, BookingEntity.STATUS_EXPIRED)
            }
        }
    }

    private suspend fun closeBookingAndReleaseCar(booking: BookingEntity, newStatus: String) {
        bookingDao.updateBookingStatus(booking.bookingId, newStatus)
        if (bookingDao.countOpenBookingsForCar(booking.carId) == 0) {
            carDao.updateCarAvailability(booking.carId, true)
        }
    }

    private fun newTransactionRef(): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return "TXN-$date-${randomCode(6)}"
    }

    private fun randomCode(length: Int): String {
        val characters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..length)
            .map { characters[secureRandom.nextInt(characters.length)] }
            .joinToString("")
    }

    fun getUsedPromoCodesLive(userId: Long): LiveData<List<String>> =
        bookingDao.getUsedPromoCodesByUserLive(userId)

    suspend fun hasUserUsedPromo(userId: Long, promoCode: String): Boolean =
        bookingDao.countUserPromoUsage(userId, promoCode.trim()) > 0

    // --- Review Operations ---
    fun getAllCarRatingSummariesLive(): LiveData<List<CarRatingSummary>> =
        reviewDao.getAllCarRatingSummariesLive()

    fun getCarRatingSummaryLive(carId: Long): LiveData<CarRatingSummary?> =
        reviewDao.getCarRatingSummaryLive(carId)

    fun getReviewsByCarLive(carId: Long): LiveData<List<ReviewEntity>> =
        reviewDao.getReviewsByCarLive(carId)

    fun getUserBookingRatingsLive(userId: Long): LiveData<List<BookingRatingPair>> =
        reviewDao.getUserBookingRatingsLive(userId)

    fun getAllBookingRatingsLive(): LiveData<List<BookingRatingPair>> =
        reviewDao.getAllBookingRatingsLive()

    suspend fun submitReview(review: ReviewEntity): Result<Long> {
        if (reviewDao.countReviewsForBooking(review.bookingId) > 0) {
            return Result.failure(IllegalStateException("You have already rated this booking."))
        }
        return Result.success(reviewDao.insertReview(review))
    }

    // --- Remote API Operations ---
    suspend fun fetchLiveExchangeRates(): Result<ExchangeRateResponse> {
        return try {
            Result.success(RetrofitClient.currencyApi.getLatestRates())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMelakaWeather(): Result<CurrentWeather?> {
        return try {
            val response = RetrofitClient.weatherApi.getMelakaWeather()
            Result.success(response.currentWeather)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
