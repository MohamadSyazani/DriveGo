package com.utem.drivego.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.utem.drivego.data.local.entity.CarEntity

@Dao
interface CarDao {
    @Query("SELECT * FROM cars ORDER BY isAvailable DESC, pricePerDay ASC")
    fun getAllCarsLive(): LiveData<List<CarEntity>>

    @Query("SELECT * FROM cars WHERE category = :category ORDER BY isAvailable DESC, pricePerDay ASC")
    fun getCarsByCategoryLive(category: String): LiveData<List<CarEntity>>

    @Query(
        "SELECT * FROM cars WHERE " +
            "(brand LIKE '%' || :query || '%' OR model LIKE '%' || :query || '%' OR plateNo LIKE '%' || :query || '%') " +
            "ORDER BY isAvailable DESC, pricePerDay ASC"
    )
    fun searchCarsLive(query: String): LiveData<List<CarEntity>>

    @Query(
        "SELECT * FROM cars WHERE category = :category AND " +
            "(brand LIKE '%' || :query || '%' OR model LIKE '%' || :query || '%' OR plateNo LIKE '%' || :query || '%') " +
            "ORDER BY isAvailable DESC, pricePerDay ASC"
    )
    fun searchCarsByCategoryLive(category: String, query: String): LiveData<List<CarEntity>>

    @Query("SELECT * FROM cars WHERE carId = :carId LIMIT 1")
    fun getCarByIdLive(carId: Long): LiveData<CarEntity?>

    @Query("SELECT * FROM cars WHERE carId = :carId LIMIT 1")
    suspend fun getCarById(carId: Long): CarEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCar(car: CarEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(cars: List<CarEntity>)

    @Update
    suspend fun updateCar(car: CarEntity)

    @Delete
    suspend fun deleteCar(car: CarEntity)

    @Query("UPDATE cars SET isAvailable = :isAvailable WHERE carId = :carId")
    suspend fun updateCarAvailability(carId: Long, isAvailable: Boolean)

    @Query("SELECT COUNT(*) FROM cars")
    suspend fun getCarCount(): Int
}
