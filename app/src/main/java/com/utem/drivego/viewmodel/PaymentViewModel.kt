package com.utem.drivego.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.PaymentEntity
import com.utem.drivego.data.repository.CarRentalRepository
import com.utem.drivego.data.repository.PaymentResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PaymentViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(AppDatabase.getInstance(application))

    private val _isProcessing = MutableLiveData<Boolean>(false)
    val isProcessing: LiveData<Boolean> = _isProcessing

    private val _paymentResult = MutableLiveData<PaymentResult?>()
    val paymentResult: LiveData<PaymentResult?> = _paymentResult

    fun getBooking(bookingId: Long): LiveData<BookingEntity?> =
        repository.getBookingByIdLive(bookingId)

    fun getPayment(bookingId: Long): LiveData<PaymentEntity?> =
        repository.getPaymentByBookingLive(bookingId)

    fun pay(bookingId: Long, userId: Long, method: String) {
        if (_isProcessing.value == true) return
        _isProcessing.value = true
        viewModelScope.launch {
            delay(1200L)
            _paymentResult.value = repository.completePayment(bookingId, userId, method)
            _isProcessing.value = false
        }
    }

    fun releaseExpiredHolds() {
        viewModelScope.launch {
            repository.releaseExpiredHolds()
        }
    }

    fun clearPaymentResult() {
        _paymentResult.value = null
    }
}
