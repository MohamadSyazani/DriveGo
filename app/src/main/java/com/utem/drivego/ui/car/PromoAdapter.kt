package com.utem.drivego.ui.car

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.utem.drivego.databinding.ItemPromoBinding

data class PromoDeal(
    val code: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val bgColorHex: String
)

/**
 * Promotions Showcase Adapter (KFC / SOCAR Style Guest & Customer Landing)
 * Tracks claimed promo code and per-account already-redeemed promo codes (1x per account).
 */
class PromoAdapter(
    private val deals: List<PromoDeal>,
    private var claimedCode: String,
    private var usedCodes: Set<String> = emptySet(),
    private val onClaimClick: (PromoDeal, Boolean) -> Unit
) : RecyclerView.Adapter<PromoAdapter.PromoViewHolder>() {

    fun updatePromoStates(claimed: String, used: Set<String>) {
        claimedCode = claimed
        usedCodes = used.map { it.uppercase() }.toSet()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PromoViewHolder {
        val binding = ItemPromoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PromoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PromoViewHolder, position: Int) {
        holder.bind(deals[position])
    }

    override fun getItemCount(): Int = deals.size

    inner class PromoViewHolder(private val binding: ItemPromoBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(deal: PromoDeal) {
            binding.cardPromo.setCardBackgroundColor(Color.parseColor(deal.bgColorHex))
            binding.tvPromoBadge.text = deal.badge
            binding.tvPromoTitle.text = deal.title
            binding.tvPromoSubtitle.text = deal.subtitle
            binding.tvPromoCodeTag.text = "CODE: ${deal.code} • 1x / account"

            val isUsed = usedCodes.contains(deal.code.uppercase())
            val isClaimed = !isUsed && claimedCode.equals(deal.code, ignoreCase = true)

            when {
                isUsed -> {
                    binding.btnClaimPromo.text = "Used ✓"
                    binding.btnClaimPromo.alpha = 0.65f
                }
                isClaimed -> {
                    binding.btnClaimPromo.text = "Claimed ✓"
                    binding.btnClaimPromo.alpha = 1.0f
                }
                else -> {
                    binding.btnClaimPromo.text = "Claim Deal"
                    binding.btnClaimPromo.alpha = 1.0f
                }
            }

            binding.btnClaimPromo.setOnClickListener {
                onClaimClick(deal, isUsed)
            }
        }
    }

    companion object {
        fun defaultDeals(): List<PromoDeal> = listOf(
            PromoDeal(
                code = "UTEM10",
                badge = "STUDENT SPECIAL",
                title = "10% OFF All Rides",
                subtitle = "Exclusive for UTeM students & staff across Melaka.",
                bgColorHex = "#0F4C81"
            ),
            PromoDeal(
                code = "FIRST20",
                badge = "NEW USER DEAL",
                title = "RM 20 Instant Rebate",
                subtitle = "Sign up today & save RM20 on your very first booking.",
                bgColorHex = "#D97706"
            ),
            PromoDeal(
                code = "WEEKEND15",
                badge = "ROADTRIP DEAL",
                title = "15% OFF 3+ Days",
                subtitle = "Perfect for balik kampung or family MPV getaways.",
                bgColorHex = "#0D9488"
            ),
            PromoDeal(
                code = "EVGREEN25",
                badge = "GO GREEN PROMO",
                title = "RM 25 OFF EV & Hybrid",
                subtitle = "Try BYD Atto 3 or Honda City e:HEV for less!",
                bgColorHex = "#15803D"
            )
        )
    }
}
