package com.utem.drivego.ui.payment

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.utem.drivego.R
import com.utem.drivego.databinding.ItemPaymentOptionBinding
import java.util.Locale

enum class PaymentMethod { FPX, WALLET, CARD }

data class PaymentOption(
    val title: String,
    val subtitle: String,
    val iconRes: Int = 0,
    val badge: String = "",
    val colorHex: String = "#0F4C81"
)

fun LinearLayout.showPaymentOptions(
    options: List<PaymentOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    removeAllViews()
    options.forEachIndexed { index, option ->
        val item = ItemPaymentOptionBinding.inflate(LayoutInflater.from(context), this, false)
        item.tvOptionTitle.text = option.title
        item.tvOptionSubtitle.text = option.subtitle
        item.tvOptionSubtitle.visibility = if (option.subtitle.isEmpty()) View.GONE else View.VISIBLE
        item.rbOption.isChecked = index == selectedIndex
        if (option.iconRes != 0) {
            item.ivOptionIcon.visibility = View.VISIBLE
            item.ivOptionIcon.setImageResource(option.iconRes)
        } else {
            item.tvOptionBadge.visibility = View.VISIBLE
            item.tvOptionBadge.text = option.badge
            item.tvOptionBadge.background = GradientDrawable().apply {
                setColor(Color.parseColor(option.colorHex))
                cornerRadius = 8 * resources.displayMetrics.density
            }
        }
        item.root.setOnClickListener { onSelect(index) }
        addView(item.root)
    }
}

class PaymentCountdown(
    private val textView: TextView,
    private val onExpired: () -> Unit
) {
    private var timer: CountDownTimer? = null

    fun start(deadlineMillis: Long) {
        stop()
        val remaining = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        timer = object : CountDownTimer(remaining + 500L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = millisUntilFinished / 1000
                val isUrgent = seconds < 60
                val textColor = if (isUrgent) R.color.status_rented else R.color.status_pending
                val background = if (isUrgent) R.color.status_rented_bg else R.color.status_pending_bg
                textView.setTextColor(ContextCompat.getColor(textView.context, textColor))
                textView.setBackgroundColor(ContextCompat.getColor(textView.context, background))
                textView.text =
                    String.format(Locale.US, "Time left to pay  %02d:%02d", seconds / 60, seconds % 60)
            }

            override fun onFinish() {
                onExpired()
            }
        }.start()
    }

    fun stop() {
        timer?.cancel()
        timer = null
    }
}
