package com.utem.drivego.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.utem.drivego.data.local.entity.PaymentEntity

@Dao
interface PaymentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Query("SELECT * FROM payments WHERE bookingId = :bookingId LIMIT 1")
    suspend fun getPaymentByBooking(bookingId: Long): PaymentEntity?

    @Query("SELECT * FROM payments WHERE bookingId = :bookingId LIMIT 1")
    fun getPaymentByBookingLive(bookingId: Long): LiveData<PaymentEntity?>

    @Query("UPDATE payments SET status = 'REFUNDED' WHERE bookingId = :bookingId AND status = 'PAID'")
    suspend fun refundPayment(bookingId: Long): Int
}
