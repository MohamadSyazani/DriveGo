package com.utem.drivego.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.UserEntity
import com.utem.drivego.data.repository.CarRentalRepository
import kotlinx.coroutines.launch

/**
 * Module 1 (Member 1): UserViewModel
 * Manages authentication, registration, and user profile updates with LiveData.
 */
class UserViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(AppDatabase.getInstance(application))

    private val _authResult = MutableLiveData<Result<UserEntity>?>()
    val authResult: LiveData<Result<UserEntity>?> = _authResult

    private val _profileUpdateStatus = MutableLiveData<String?>()
    val profileUpdateStatus: LiveData<String?> = _profileUpdateStatus

    fun login(email: String, password: String) {
        viewModelScope.launch {
            val user = repository.login(email, password)
            if (user != null) {
                _authResult.value = Result.success(user)
            } else {
                _authResult.value = Result.failure(IllegalArgumentException("Invalid email or password."))
            }
        }
    }

    fun register(
        fullName: String,
        email: String,
        password: String,
        phone: String,
        licenseNo: String
    ) {
        viewModelScope.launch {
            val newUser = UserEntity(
                fullName = fullName.trim(),
                email = email.trim(),
                password = password,
                phone = phone.trim(),
                licenseNo = licenseNo.trim(),
                role = "USER"
            )
            val result = repository.registerUser(newUser)
            result.onSuccess { newId ->
                _authResult.value = Result.success(newUser.copy(userId = newId))
            }.onFailure { err ->
                _authResult.value = Result.failure(err)
            }
        }
    }

    fun getUserLive(userId: Long): LiveData<UserEntity?> = repository.getUserByIdLive(userId)

    fun updateProfile(userId: Long, fullName: String, phone: String, licenseNo: String) {
        viewModelScope.launch {
            val existing = repository.getUserById(userId)
            if (existing != null) {
                repository.updateUser(
                    existing.copy(
                        fullName = fullName.trim(),
                        phone = phone.trim(),
                        licenseNo = licenseNo.trim()
                    )
                )
                _profileUpdateStatus.value = "Profile updated successfully!"
            } else {
                _profileUpdateStatus.value = "Unable to find user account."
            }
        }
    }

    fun clearAuthResult() {
        _authResult.value = null
    }

    fun clearProfileStatus() {
        _profileUpdateStatus.value = null
    }
}
