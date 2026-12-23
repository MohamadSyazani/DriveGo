package com.utem.drivego.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingRatingPair
import com.utem.drivego.data.local.entity.BookingWithUser
import com.utem.drivego.data.local.entity.PaymentEntity
import com.utem.drivego.data.local.entity.ReviewEntity
import com.utem.drivego.data.repository.CancelResult
import com.utem.drivego.data.repository.CarRentalRepository
import kotlinx.coroutines.launch

/**
 * Module 3 & 4 (Members 3 & 4): BookingViewModel
 * Handles creating bookings, customer return requests (PENDING_RETURN),
 * Admin return confirmation/rejection, and booking cancellation.
 */
class BookingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(AppDatabase.getInstance(application))

    private val _bookingCreatedId = MutableLiveData<Long?>()
    val bookingCreatedId: LiveData<Long?> = _bookingCreatedId

    private val _bookingFailed = MutableLiveData<Boolean>(false)
    val bookingFailed: LiveData<Boolean> = _bookingFailed

    private var isSubmittingBooking = false

    private val _actionMessage = MutableLiveData<String?>()
    val actionMessage: LiveData<String?> = _actionMessage

    fun getBookingsWithUser(userId: Long, isAdmin: Boolean): LiveData<List<BookingWithUser>> {
        return if (isAdmin) {
            repository.getAllBookingsWithUserLive()
        } else {
            repository.getBookingsWithUserByUserLive(userId)
        }
    }

    fun getUsedPromoCodes(userId: Long): LiveData<List<String>> =
        repository.getUsedPromoCodesLive(userId)

    suspend fun hasUserUsedPromo(userId: Long, promoCode: String): Boolean =
        repository.hasUserUsedPromo(userId, promoCode)

    fun getRatedBookingsLive(userId: Long, isAdmin: Boolean): LiveData<List<BookingRatingPair>> {
        return if (isAdmin) {
            repository.getAllBookingRatingsLive()
        } else {
            repository.getUserBookingRatingsLive(userId)
        }
    }

    fun submitReview(
        booking: BookingEntity,
        userId: Long,
        reviewerName: String,
        rating: Float,
        comment: String
    ) {
        viewModelScope.launch {
            val cleanComment = comment.trim().ifEmpty { "Great car and smooth rental experience!" }
            val result = repository.submitReview(
                ReviewEntity(
                    bookingId = booking.bookingId,
                    carId = booking.carId,
                    userId = userId,
                    reviewerName = reviewerName,
                    rating = rating,
                    comment = cleanComment
                )
            )
            result.onSuccess {
                _actionMessage.value = "Thank you for rating ${booking.carTitle} (★ ${rating.toInt()})!"
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Unable to submit review."
            }
        }
    }

    fun confirmBooking(booking: BookingEntity) {
        if (isSubmittingBooking) return
        isSubmittingBooking = true
        viewModelScope.launch {
            val id = repository.createBooking(booking)
            if (id != null) {
                _bookingCreatedId.value = id
            } else {
                _bookingFailed.value = true
            }
        }
    }

    /** Customer submits return request -> awaits Admin confirmation */
    fun requestReturnCar(booking: BookingEntity) {
        viewModelScope.launch {
            repository.requestReturn(booking)
            _actionMessage.value =
                "Return request submitted for ${booking.carTitle}. Waiting for Admin confirmation."
        }
    }

    /** Admin confirms vehicle return -> marks COMPLETED & makes car Available again */
    fun confirmReturnCar(booking: BookingEntity) {
        viewModelScope.launch {
            repository.completeBooking(booking)
            _actionMessage.value =
                "Return confirmed! ${booking.carTitle} (${booking.plateNo}) is now Available."
        }
    }

    /** Admin rejects premature return -> reverts status back to ACTIVE */
    fun rejectReturnCar(booking: BookingEntity) {
        viewModelScope.launch {
            repository.rejectReturn(booking)
            _actionMessage.value =
                "Return request for #${booking.bookingId} rejected. Status reverted to ACTIVE."
        }
    }

    fun cancelBooking(booking: BookingEntity) {
        viewModelScope.launch {
            _actionMessage.value = when (repository.cancelBooking(booking.bookingId)) {
                CancelResult.REFUNDED ->
                    "Booking #${booking.bookingId} cancelled. Payment refunded."
                CancelResult.CANCELLED -> "Booking #${booking.bookingId} cancelled."
                CancelResult.NOT_ALLOWED -> "This booking can no longer be cancelled."
            }
        }
    }

    fun confirmPickup(booking: BookingEntity) {
        viewModelScope.launch {
            _actionMessage.value = if (repository.confirmPickup(booking.bookingId)) {
                "Pickup confirmed. ${booking.carTitle} handed over to customer."
            } else {
                "This booking is not ready for pickup."
            }
        }
    }

    suspend fun getPayment(bookingId: Long): PaymentEntity? =
        repository.getPaymentByBooking(bookingId)

    fun releaseExpiredHolds() {
        viewModelScope.launch {
            repository.releaseExpiredHolds()
        }
    }

    fun clearBookingCreated() {
        _bookingCreatedId.value = null
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }
}
