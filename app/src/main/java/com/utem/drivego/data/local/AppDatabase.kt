package com.utem.drivego.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.utem.drivego.data.local.dao.BookingDao
import com.utem.drivego.data.local.dao.CarDao
import com.utem.drivego.data.local.dao.UserDao
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.local.entity.UserEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [UserEntity::class, CarEntity::class, BookingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun carDao(): CarDao
    abstract fun bookingDao(): BookingDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "drivego_database"
                )
                    .addCallback(DatabaseSeedCallback(context.applicationContext))
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseSeedCallback(
        private val appContext: Context
    ) : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            CoroutineScope(Dispatchers.IO).launch {
                val database = getInstance(appContext)
                seedInitialData(database)
            }
        }

        private suspend fun seedInitialData(database: AppDatabase) {
            // Demo accounts (Customer & Admin) for quick testing and presentation
            database.userDao().insertUsersIgnore(
                listOf(
                    UserEntity(
                        fullName = "Ali Bin Abu",
                        email = "ali@utem.edu.my",
                        password = "password123",
                        phone = "012-3456789",
                        licenseNo = "D-980123-04-5521",
                        role = "USER"
                    ),
                    UserEntity(
                        fullName = "DriveGo Admin",
                        email = "admin@utem.edu.my",
                        password = "admin123",
                        phone = "019-8887766",
                        licenseNo = "ADM-0001",
                        role = "ADMIN"
                    )
                )
            )

            // Pre-populated Malaysian car rental fleet
            database.carDao().insertAll(
                listOf(
                    CarEntity(
                        brand = "Perodua",
                        model = "Myvi 1.5 AV",
                        plateNo = "MDE 4521",
                        category = "Compact",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Petrol",
                        pricePerDay = 110.0,
                        isAvailable = true,
                        description = "Fuel-efficient hatchback ideal for Melaka town trips and student travel around UTeM."
                    ),
                    CarEntity(
                        brand = "Perodua",
                        model = "Bezza 1.3 X",
                        plateNo = "MCK 8812",
                        category = "Sedan",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Petrol",
                        pricePerDay = 100.0,
                        isAvailable = true,
                        description = "Economical compact sedan with a spacious 508L boot for luggage and daily errands."
                    ),
                    CarEntity(
                        brand = "Honda",
                        model = "City 1.5 RS e:HEV",
                        plateNo = "VJA 3319",
                        category = "Sedan",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Hybrid",
                        pricePerDay = 175.0,
                        isAvailable = true,
                        description = "Smooth hybrid sedan equipped with Honda Sensing safety suite and Apple CarPlay."
                    ),
                    CarEntity(
                        brand = "Toyota",
                        model = "Vios 1.5 G",
                        plateNo = "MBW 7045",
                        category = "Sedan",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Petrol",
                        pricePerDay = 165.0,
                        isAvailable = true,
                        description = "Comfortable executive sedan with 360-degree camera and smooth highway cruising."
                    ),
                    CarEntity(
                        brand = "Proton",
                        model = "X50 1.5T Flagship",
                        plateNo = "MDT 9020",
                        category = "SUV",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Petrol",
                        pricePerDay = 210.0,
                        isAvailable = true,
                        description = "Turbocharged compact SUV with panoramic sunroof and adaptive cruise control."
                    ),
                    CarEntity(
                        brand = "Honda",
                        model = "CR-V 1.5 Turbo",
                        plateNo = "VKP 1188",
                        category = "SUV",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "Petrol",
                        pricePerDay = 280.0,
                        isAvailable = true,
                        description = "Spacious family SUV with generous cabin legroom and premium ride comfort."
                    ),
                    CarEntity(
                        brand = "Perodua",
                        model = "Alza 1.5 AV",
                        plateNo = "MDP 6634",
                        category = "MPV",
                        transmission = "Auto",
                        seats = 7,
                        fuelType = "Petrol",
                        pricePerDay = 195.0,
                        isAvailable = true,
                        description = "Modern 7-seater MPV suitable for family vacations, group outings, and airport transfers."
                    ),
                    CarEntity(
                        brand = "BYD",
                        model = "Atto 3 Extended",
                        plateNo = "EV 2026",
                        category = "SUV",
                        transmission = "Auto",
                        seats = 5,
                        fuelType = "EV",
                        pricePerDay = 260.0,
                        isAvailable = true,
                        description = "Zero-emission electric SUV with 480km range and fast DC charging support."
                    )
                )
            )
        }
    }
}
