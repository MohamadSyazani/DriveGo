package com.utem.drivego.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingWithUser

@Dao
interface BookingDao {
    @Query("SELECT * FROM bookings WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun getBookingsByUserLive(userId: Long): LiveData<List<BookingEntity>>

    @Query("SELECT * FROM bookings ORDER BY createdAtMillis DESC")
    fun getAllBookingsLive(): LiveData<List<BookingEntity>>

    @Query(
        """
        SELECT b.*,
               u.fullName AS customerName,
               u.email AS customerEmail,
               u.phone AS customerPhone,
               u.licenseNo AS customerLicense
        FROM bookings b
        INNER JOIN users u ON b.userId = u.userId
        WHERE b.userId = :userId
        ORDER BY b.pickupDateMillis DESC, b.createdAtMillis DESC
        """
    )
    fun getBookingsWithUserByUserLive(userId: Long): LiveData<List<BookingWithUser>>

    @Query(
        """
        SELECT b.*,
               u.fullName AS customerName,
               u.email AS customerEmail,
               u.phone AS customerPhone,
               u.licenseNo AS customerLicense
        FROM bookings b
        INNER JOIN users u ON b.userId = u.userId
        ORDER BY b.pickupDateMillis DESC, b.createdAtMillis DESC
        """
    )
    fun getAllBookingsWithUserLive(): LiveData<List<BookingWithUser>>

    @Query("SELECT * FROM bookings WHERE bookingId = :bookingId LIMIT 1")
    fun getBookingByIdLive(bookingId: Long): LiveData<BookingEntity?>

    @Query("SELECT * FROM bookings WHERE status IN ('ACTIVE', 'OVERDUE')")
    suspend fun getMonitoredBookingsSync(): List<BookingEntity>

    @Query(
        "SELECT COUNT(*) FROM bookings " +
                "WHERE carId = :carId AND status IN " +
                "('PENDING_PAYMENT', 'CONFIRMED', 'ACTIVE', 'PENDING_RETURN', 'OVERDUE')"
    )
    suspend fun countOpenBookingsForCar(carId: Long): Int

    @Query("SELECT COUNT(*) FROM bookings WHERE carId = :carId")
    suspend fun countBookingsForCar(carId: Long): Int

    @Query("SELECT * FROM bookings WHERE bookingId = :bookingId LIMIT 1")
    suspend fun getBookingById(bookingId: Long): BookingEntity?

    @Query("SELECT * FROM bookings WHERE status = 'PENDING_PAYMENT' AND paymentDeadlineMillis <= :now")
    suspend fun getExpiredHolds(now: Long): List<BookingEntity>

    @Query("UPDATE bookings SET status = 'CONFIRMED' WHERE bookingId = :bookingId")
    suspend fun confirmPaidBooking(bookingId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooking(booking: BookingEntity): Long

    @Update
    suspend fun updateBooking(booking: BookingEntity)

    @Query("UPDATE bookings SET status = :status WHERE bookingId = :bookingId")
    suspend fun updateBookingStatus(bookingId: Long, status: String)

    @Query(
        "SELECT DISTINCT promoCode FROM bookings " +
                "WHERE userId = :userId AND promoCode != '' AND status NOT IN ('CANCELLED', 'EXPIRED')"
    )
    fun getUsedPromoCodesByUserLive(userId: Long): LiveData<List<String>>

    @Query(
        "SELECT COUNT(*) FROM bookings " +
                "WHERE userId = :userId AND UPPER(promoCode) = UPPER(:promoCode) " +
                "AND status NOT IN ('CANCELLED', 'EXPIRED')"
    )
    suspend fun countUserPromoUsage(userId: Long, promoCode: String): Int
}
