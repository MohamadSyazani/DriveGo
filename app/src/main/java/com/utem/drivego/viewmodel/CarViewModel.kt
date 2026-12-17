package com.utem.drivego.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.data.remote.RetrofitClient
import com.utem.drivego.data.repository.CarRentalRepository
import kotlinx.coroutines.launch

/**
 * Module 2 & 5 (Members 2 & 5): CarViewModel
 * Handles reactive car catalogue filtering/searching via Room + LiveData,
 * Admin CRUD operations, and live REST API data (Currency + Melaka Weather).
 */
class CarViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(AppDatabase.getInstance(application))
    private val sessionManager = SessionManager(application)

    private val selectedCategory = MutableLiveData("All")
    private val searchQuery = MutableLiveData("")

    private val filterTrigger = MediatorLiveData<Pair<String, String>>().apply {
        value = "All" to ""
        addSource(selectedCategory) { cat -> value = cat to (searchQuery.value ?: "") }
        addSource(searchQuery) { q -> value = (selectedCategory.value ?: "All") to q }
    }

    val filteredCars: LiveData<List<CarEntity>> = filterTrigger.switchMap { (category, query) ->
        val trimmed = query.trim()
        when {
            category == "All" && trimmed.isEmpty() -> repository.getAllCarsLive()
            category == "All" -> repository.searchCarsLive(trimmed)
            trimmed.isEmpty() -> repository.getCarsByCategoryLive(category)
            else -> repository.searchCarsByCategoryLive(category, trimmed)
        }
    }

    val allCars: LiveData<List<CarEntity>> = repository.getAllCarsLive()

    private val _weatherSummary = MutableLiveData("Loading Melaka pickup weather...")
    val weatherSummary: LiveData<String> = _weatherSummary

    private val _currencySummary = MutableLiveData("Loading live MYR rates...")
    val currencySummary: LiveData<String> = _currencySummary

    fun setCategory(category: String) {
        selectedCategory.value = category
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun getCarByIdLive(carId: Long): LiveData<CarEntity?> = repository.getCarByIdLive(carId)

    fun addCar(car: CarEntity) {
        viewModelScope.launch {
            repository.insertCar(car)
        }
    }

    fun updateCar(car: CarEntity) {
        viewModelScope.launch {
            repository.updateCar(car)
        }
    }

    fun deleteCar(car: CarEntity) {
        viewModelScope.launch {
            repository.deleteCar(car)
        }
    }

    fun refreshLiveApis() {
        viewModelScope.launch {
            repository.fetchMelakaWeather()
                .onSuccess { weather ->
                    if (weather != null) {
                        val condition = RetrofitClient.weatherCodeToLabel(weather.weathercode)
                        _weatherSummary.value =
                            "UTeM / Melaka Hub: ${weather.temperature}°C • $condition"
                    } else {
                        _weatherSummary.value = "UTeM / Melaka Hub: Weather unavailable"
                    }
                }
                .onFailure {
                    _weatherSummary.value = "UTeM / Melaka Hub: Offline mode"
                }
        }

        viewModelScope.launch {
            repository.fetchLiveExchangeRates()
                .onSuccess { data ->
                    val usd = data.rates["USD"] ?: sessionManager.getUsdRate()
                    val sgd = data.rates["SGD"] ?: sessionManager.getSgdRate()
                    sessionManager.saveExchangeRates(usd, sgd)
                    _currencySummary.value = String.format(
                        "Live Rate: 1 MYR = %.2f USD | %.2f SGD",
                        usd,
                        sgd
                    )
                }
                .onFailure {
                    _currencySummary.value = String.format(
                        "Cached Rate: 1 MYR = %.2f USD | %.2f SGD",
                        sessionManager.getUsdRate(),
                        sessionManager.getSgdRate()
                    )
                }
        }
    }
}
