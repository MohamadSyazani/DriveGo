package com.utem.drivego.ui.car

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ActivityAdminManageCarBinding
import com.utem.drivego.databinding.DialogAddEditCarBinding
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.viewmodel.CarViewModel

/**
 * Module 5 (Member 5): AdminManageCarActivity
 * Full CRUD management (Create, Read, Update, Delete) for cars stored in Room Database.
 */
class AdminManageCarActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminManageCarBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var carAdapter: CarAdapter
    private val carViewModel: CarViewModel by viewModels()

    private val categories = listOf("Compact", "Sedan", "SUV", "MPV")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminManageCarBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        sessionManager = SessionManager(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        carAdapter = CarAdapter(
            sessionManager = sessionManager,
            onCarClick = { car -> showCarDialog(car) },
            onCarLongClick = { car -> confirmDeleteCar(car) }
        )

        binding.rvAdminCars.layoutManager = LinearLayoutManager(this)
        binding.rvAdminCars.adapter = carAdapter

        carViewModel.allCars.observe(this) { cars ->
            carAdapter.submitList(cars)
        }

        binding.fabAddCar.setOnClickListener {
            showCarDialog(null)
        }
    }

    private fun showCarDialog(existingCar: CarEntity?) {
        val dialogBinding = DialogAddEditCarBinding.inflate(layoutInflater)
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        dialogBinding.spinnerCategory.adapter = spinnerAdapter

        if (existingCar != null) {
            dialogBinding.etBrand.setText(existingCar.brand)
            dialogBinding.etModel.setText(existingCar.model)
            dialogBinding.etPlate.setText(existingCar.plateNo)
            dialogBinding.etPrice.setText(existingCar.pricePerDay.toString())
            dialogBinding.etSeats.setText(existingCar.seats.toString())
            dialogBinding.etDescription.setText(existingCar.description)
            dialogBinding.cbAvailable.isChecked = existingCar.isAvailable
            val catIndex = categories.indexOf(existingCar.category).coerceAtLeast(0)
            dialogBinding.spinnerCategory.setSelection(catIndex)
        }

        val title = if (existingCar == null) "Add New Vehicle" else "Edit Vehicle"

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(dialogBinding.root)
            .setPositiveButton("Save") { _, _ ->
                val brand = dialogBinding.etBrand.text.toString().trim()
                val model = dialogBinding.etModel.text.toString().trim()
                val plate = dialogBinding.etPlate.text.toString().trim().uppercase()
                val category = categories[dialogBinding.spinnerCategory.selectedItemPosition]
                val price = dialogBinding.etPrice.text.toString().toDoubleOrNull()
                val seats = dialogBinding.etSeats.text.toString().toIntOrNull() ?: 5
                val desc = dialogBinding.etDescription.text.toString().trim()
                    .ifEmpty { "Well-maintained $brand $model ready for rental." }
                val available = dialogBinding.cbAvailable.isChecked

                if (brand.isEmpty() || model.isEmpty() || plate.isEmpty() || price == null || price <= 0) {
                    Toast.makeText(this, "Please fill valid brand, model, plate & price.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                if (existingCar == null) {
                    carViewModel.addCar(
                        CarEntity(
                            brand = brand,
                            model = model,
                            plateNo = plate,
                            category = category,
                            transmission = "Auto",
                            seats = seats,
                            fuelType = "Petrol",
                            pricePerDay = price,
                            isAvailable = available,
                            description = desc
                        )
                    )
                    Toast.makeText(this, "Added $brand $model to fleet.", Toast.LENGTH_SHORT).show()
                } else {
                    carViewModel.updateCar(
                        existingCar.copy(
                            brand = brand,
                            model = model,
                            plateNo = plate,
                            category = category,
                            seats = seats,
                            pricePerDay = price,
                            isAvailable = available,
                            description = desc
                        )
                    )
                    Toast.makeText(this, "Updated $brand $model.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteCar(car: CarEntity) {
        AlertDialog.Builder(this)
            .setTitle("Delete Vehicle")
            .setMessage("Remove ${car.brand} ${car.model} (${car.plateNo}) from fleet?")
            .setPositiveButton("Delete") { _, _ ->
                carViewModel.deleteCar(car)
                Toast.makeText(this, "Vehicle deleted.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
