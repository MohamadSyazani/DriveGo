package com.utem.drivego.ui.car

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.utem.drivego.data.local.entity.ReviewEntity
import com.utem.drivego.databinding.ItemReviewBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReviewAdapter :
    ListAdapter<ReviewEntity, ReviewAdapter.ReviewViewHolder>(ReviewDiffCallback()) {

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val binding = ItemReviewBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ReviewViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ReviewViewHolder(private val binding: ItemReviewBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(review: ReviewEntity) {
            binding.tvReviewerName.text = review.reviewerName
            binding.tvReviewStars.text = String.format("★ %.1f", review.rating)
            binding.tvReviewDate.text = dateFormat.format(Date(review.createdAtMillis))
            binding.tvReviewComment.text = review.comment
        }
    }

    class ReviewDiffCallback : DiffUtil.ItemCallback<ReviewEntity>() {
        override fun areItemsTheSame(oldItem: ReviewEntity, newItem: ReviewEntity): Boolean =
            oldItem.reviewId == newItem.reviewId

        override fun areContentsTheSame(oldItem: ReviewEntity, newItem: ReviewEntity): Boolean =
            oldItem == newItem
    }
}
