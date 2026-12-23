package com.utem.drivego.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = BookingEntity::class,
            parentColumns = ["bookingId"],
            childColumns = ["bookingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["bookingId"], unique = true)]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true)
    val paymentId: Long = 0,
    val bookingId: Long,
    val method: String,
    val transactionRef: String,
    val amountMyr: Double,
    val status: String = STATUS_PAID,
    val paidAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_PAID = "PAID"
        const val STATUS_REFUNDED = "REFUNDED"
    }
}
