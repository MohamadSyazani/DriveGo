package com.utem.drivego.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    val userId: Long = 0,
    val fullName: String,
    val email: String,
    val password: String,
    val phone: String,
    val licenseNo: String,
    val role: String = "USER"
)
