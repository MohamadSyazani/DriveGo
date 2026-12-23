package com.utem.drivego.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cars")
data class CarEntity(
    @PrimaryKey(autoGenerate = true)
    val carId: Long = 0,
    val brand: String,
    val model: String,
    val plateNo: String,
    val category: String,      // Compact, Sedan, SUV, MPV
    val transmission: String,  // Auto, Manual
    val seats: Int,
    val fuelType: String,      // Petrol, Hybrid, EV
    val pricePerDay: Double,   // Price in MYR
    val isAvailable: Boolean = true,
    val description: String,
    val imagePath: String = "" // Optional custom image path saved in app storage by Admin
)
