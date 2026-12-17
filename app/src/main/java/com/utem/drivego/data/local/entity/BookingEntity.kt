package com.utem.drivego.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookings",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["userId"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CarEntity::class,
            parentColumns = ["carId"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("userId"), Index("carId")]
)
data class BookingEntity(
    @PrimaryKey(autoGenerate = true)
    val bookingId: Long = 0,
    val userId: Long,
    val carId: Long,
    val carTitle: String,
    val plateNo: String,
    val pickupDateMillis: Long,
    val returnDateMillis: Long,
    val totalDays: Int,
    val pickupLocation: String,
    val promoCode: String,
    val totalPriceMyr: Double,
    val status: String = STATUS_ACTIVE,
    val inspectionPassed: Boolean = true,
    val inspectionNotes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_PENDING_RETURN = "PENDING_RETURN"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_OVERDUE = "OVERDUE"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}
