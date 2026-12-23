package com.utem.drivego.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Module 4 & 5: ReviewEntity (Table 4 in Room SQLite Database)
 * Stores verified customer ratings & comments for COMPLETED bookings (1 review per booking).
 */
@Entity(
    tableName = "reviews",
    foreignKeys = [
        ForeignKey(
            entity = BookingEntity::class,
            parentColumns = ["bookingId"],
            childColumns = ["bookingId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CarEntity::class,
            parentColumns = ["carId"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["userId"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["bookingId"], unique = true),
        Index(value = ["carId"]),
        Index(value = ["userId"])
    ]
)
data class ReviewEntity(
    @PrimaryKey(autoGenerate = true)
    val reviewId: Long = 0,
    val bookingId: Long,
    val carId: Long,
    val userId: Long,
    val reviewerName: String,
    val rating: Float,
    val comment: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class CarRatingSummary(
    val carId: Long,
    val avgRating: Double,
    val reviewCount: Int
)

data class BookingRatingPair(
    val bookingId: Long,
    val rating: Float
)
