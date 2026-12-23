package com.utem.drivego.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.utem.drivego.data.local.entity.BookingRatingPair
import com.utem.drivego.data.local.entity.CarRatingSummary
import com.utem.drivego.data.local.entity.ReviewEntity

@Dao
interface ReviewDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReview(review: ReviewEntity): Long

    @Query("SELECT * FROM reviews WHERE carId = :carId ORDER BY createdAtMillis DESC")
    fun getReviewsByCarLive(carId: Long): LiveData<List<ReviewEntity>>

    @Query(
        "SELECT carId, AVG(rating) AS avgRating, COUNT(*) AS reviewCount " +
            "FROM reviews GROUP BY carId"
    )
    fun getAllCarRatingSummariesLive(): LiveData<List<CarRatingSummary>>

    @Query(
        "SELECT carId, AVG(rating) AS avgRating, COUNT(*) AS reviewCount " +
            "FROM reviews WHERE carId = :carId GROUP BY carId"
    )
    fun getCarRatingSummaryLive(carId: Long): LiveData<CarRatingSummary?>

    @Query("SELECT bookingId, rating FROM reviews WHERE userId = :userId")
    fun getUserBookingRatingsLive(userId: Long): LiveData<List<BookingRatingPair>>

    @Query("SELECT bookingId, rating FROM reviews")
    fun getAllBookingRatingsLive(): LiveData<List<BookingRatingPair>>

    @Query("SELECT COUNT(*) FROM reviews WHERE bookingId = :bookingId")
    suspend fun countReviewsForBooking(bookingId: Long): Int
}
