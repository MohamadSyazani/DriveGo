package com.utem.drivego.data.local.entity

import androidx.room.Embedded

/**
 * Relational query model combining BookingEntity with Customer details from UserEntity.
 * Allows Admin to inspect full renter details (name, email, phone, driving license)
 * without altering existing table schemas.
 */
data class BookingWithUser(
    @Embedded val booking: BookingEntity,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val customerLicense: String
)
