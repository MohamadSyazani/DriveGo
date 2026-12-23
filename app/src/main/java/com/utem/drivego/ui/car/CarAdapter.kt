package com.utem.drivego.ui.car

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.CarEntity
import com.utem.drivego.data.local.entity.CarRatingSummary
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ItemCarBinding

/**
 * Module 2 (Member 2): CarAdapter for RecyclerView
 * Displays car details, availability badge, converted daily rate, and live average star rating.
 */
class CarAdapter(
    private val sessionManager: SessionManager,
    private val onCarClick: (CarEntity) -> Unit,
    private val onCarLongClick: ((CarEntity) -> Unit)? = null
) : ListAdapter<CarEntity, CarAdapter.CarViewHolder>(CarDiffCallback()) {

    private var ratingsMap: Map<Long, CarRatingSummary> = emptyMap()

    fun updateRatings(summaries: List<CarRatingSummary>) {
        ratingsMap = summaries.associateBy { it.carId }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CarViewHolder {
        val binding = ItemCarBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return CarViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CarViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class CarViewHolder(private val binding: ItemCarBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(car: CarEntity) {
            val ctx = binding.root.context
            CarImageHelper.bindCarImage(binding.ivCarIcon, car)
            binding.tvCarTitle.text = "${car.brand} ${car.model}"
            binding.tvCarSpecs.text = "${car.category} • ${car.transmission} • ${car.seats} Seats • ${car.fuelType}"
            binding.tvPlateNo.text = "Plate: ${car.plateNo}"
            binding.tvPricePerDay.text = "${sessionManager.formatPrice(car.pricePerDay)} / day"

            val ratingInfo = ratingsMap[car.carId]
            if (ratingInfo != null && ratingInfo.reviewCount > 0) {
                val label = if (ratingInfo.reviewCount == 1) "review" else "reviews"
                binding.tvCarRating.text =
                    String.format("★ %.1f (%d %s)", ratingInfo.avgRating, ratingInfo.reviewCount, label)
                binding.tvCarRating.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
            } else {
                binding.tvCarRating.text = "★ New • No reviews yet"
                binding.tvCarRating.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            }

            if (car.isAvailable) {
                binding.tvStatusBadge.text = "Available"
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_available))
                binding.tvStatusBadge.background.setTint(ContextCompat.getColor(ctx, R.color.status_available_bg))
            } else {
                binding.tvStatusBadge.text = "Rented"
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_rented))
                binding.tvStatusBadge.background.setTint(ContextCompat.getColor(ctx, R.color.status_rented_bg))
            }

            binding.root.setOnClickListener { onCarClick(car) }
            binding.root.setOnLongClickListener {
                onCarLongClick?.invoke(car)
                onCarLongClick != null
            }
        }
    }

    class CarDiffCallback : DiffUtil.ItemCallback<CarEntity>() {
        override fun areItemsTheSame(oldItem: CarEntity, newItem: CarEntity): Boolean =
            oldItem.carId == newItem.carId

        override fun areContentsTheSame(oldItem: CarEntity, newItem: CarEntity): Boolean =
            oldItem == newItem
    }
}
