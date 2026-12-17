package com.utem.drivego.ui.booking

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.local.entity.BookingWithUser
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.databinding.ItemBookingBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Module 4 (Member 4): BookingAdapter for RecyclerView
 * Displays bookings with renter info (for Admin), two-step return verification,
 * and tap-to-inspect full booking & renter popup details.
 */
class BookingAdapter(
    private val sessionManager: SessionManager,
    private val onCardClick: (BookingWithUser) -> Unit,
    private val onCustomerReturnClick: (BookingEntity) -> Unit,
    private val onAdminConfirmReturnClick: (BookingEntity) -> Unit,
    private val onAdminRejectReturnClick: (BookingEntity) -> Unit,
    private val onCancelClick: (BookingEntity) -> Unit
) : ListAdapter<BookingWithUser, BookingAdapter.BookingViewHolder>(BookingDiffCallback()) {

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BookingViewHolder {
        val binding = ItemBookingBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return BookingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: BookingViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class BookingViewHolder(private val binding: ItemBookingBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BookingWithUser) {
            val booking = item.booking
            val ctx = binding.root.context
            val isAdmin = sessionManager.isAdmin()

            binding.tvBookingCarTitle.text = "#${booking.bookingId} • ${booking.carTitle} (${booking.plateNo})"

            if (isAdmin) {
                binding.tvRenterSummary.visibility = View.VISIBLE
                binding.tvRenterSummary.text = "Renter: ${item.customerName} • ${item.customerPhone}"
            } else {
                binding.tvRenterSummary.visibility = View.GONE
            }

            val pickupStr = dateFormat.format(Date(booking.pickupDateMillis))
            val returnStr = dateFormat.format(Date(booking.returnDateMillis))
            binding.tvBookingDates.text = "$pickupStr → $returnStr (${booking.totalDays} day(s))"
            binding.tvBookingLocation.text = "Pickup: ${booking.pickupLocation}"
            binding.tvBookingInspection.text =
                "Inspection: ${if (booking.inspectionPassed) "Passed" else "Pending"} (${booking.inspectionNotes})"

            val promoSuffix = if (booking.promoCode.isNotEmpty()) " • Promo: ${booking.promoCode}" else ""
            binding.tvBookingTotal.text = "Total: ${sessionManager.formatPrice(booking.totalPriceMyr)}$promoSuffix"

            binding.root.setOnClickListener { onCardClick(item) }

            // Reset visibility
            binding.tvPendingHint.visibility = View.GONE
            binding.layoutActions.visibility = View.GONE
            binding.btnReturnCar.visibility = View.VISIBLE
            binding.btnCancelBooking.visibility = View.VISIBLE

            when (booking.status) {
                BookingEntity.STATUS_ACTIVE -> {
                    binding.tvBookingStatus.text = "ACTIVE"
                    binding.tvBookingStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_available))
                    binding.tvBookingStatus.background.setTint(ContextCompat.getColor(ctx, R.color.status_available_bg))
                    binding.layoutActions.visibility = View.VISIBLE

                    if (isAdmin) {
                        binding.btnReturnCar.text = "Confirm Return"
                        binding.btnReturnCar.setOnClickListener { onAdminConfirmReturnClick(booking) }
                    } else {
                        binding.btnReturnCar.text = "Return Car"
                        binding.btnReturnCar.setOnClickListener { onCustomerReturnClick(booking) }
                    }
                    binding.btnCancelBooking.text = "Cancel"
                    binding.btnCancelBooking.setOnClickListener { onCancelClick(booking) }
                }

                BookingEntity.STATUS_PENDING_RETURN -> {
                    binding.tvBookingStatus.text = "PENDING RETURN"
                    binding.tvBookingStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_pending))
                    binding.tvBookingStatus.background.setTint(ContextCompat.getColor(ctx, R.color.status_pending_bg))
                    binding.tvPendingHint.visibility = View.VISIBLE

                    if (isAdmin) {
                        binding.tvPendingHint.text =
                            "Customer requested vehicle return. Tap card to review or confirm below."
                        binding.layoutActions.visibility = View.VISIBLE
                        binding.btnReturnCar.text = "Confirm Return"
                        binding.btnCancelBooking.text = "Reject"
                        binding.btnReturnCar.setOnClickListener { onAdminConfirmReturnClick(booking) }
                        binding.btnCancelBooking.setOnClickListener { onAdminRejectReturnClick(booking) }
                    } else {
                        binding.tvPendingHint.text =
                            "Return submitted — waiting for Admin confirmation."
                        binding.layoutActions.visibility = View.GONE
                    }
                }

                BookingEntity.STATUS_OVERDUE -> {
                    binding.tvBookingStatus.text = "OVERDUE"
                    binding.tvBookingStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_overdue))
                    binding.tvBookingStatus.background.setTint(ContextCompat.getColor(ctx, R.color.status_rented_bg))
                    binding.layoutActions.visibility = View.VISIBLE
                    binding.btnCancelBooking.visibility = View.GONE

                    if (isAdmin) {
                        binding.btnReturnCar.text = "Confirm Return"
                        binding.btnReturnCar.setOnClickListener { onAdminConfirmReturnClick(booking) }
                    } else {
                        binding.btnReturnCar.text = "Return Car"
                        binding.btnReturnCar.setOnClickListener { onCustomerReturnClick(booking) }
                    }
                }

                else -> {
                    binding.tvBookingStatus.text = booking.status
                    binding.tvBookingStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_completed))
                    binding.tvBookingStatus.background.setTint(ContextCompat.getColor(ctx, R.color.status_completed_bg))
                    binding.layoutActions.visibility = View.GONE
                }
            }
        }
    }

    class BookingDiffCallback : DiffUtil.ItemCallback<BookingWithUser>() {
        override fun areItemsTheSame(oldItem: BookingWithUser, newItem: BookingWithUser): Boolean =
            oldItem.booking.bookingId == newItem.booking.bookingId

        override fun areContentsTheSame(oldItem: BookingWithUser, newItem: BookingWithUser): Boolean =
            oldItem == newItem
    }
}
