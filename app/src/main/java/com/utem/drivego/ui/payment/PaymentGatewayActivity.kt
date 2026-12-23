package com.utem.drivego.ui.payment

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.data.prefs.SessionManager
import com.utem.drivego.data.repository.PaymentResult
import com.utem.drivego.databinding.ActivityPaymentGatewayBinding
import com.utem.drivego.ui.PHONE_ERROR_MESSAGE
import com.utem.drivego.ui.applyNavBarBottomMargin
import com.utem.drivego.ui.applyStatusBarTopPadding
import com.utem.drivego.ui.isValidPhoneDigits
import com.utem.drivego.viewmodel.PaymentViewModel
import java.util.Calendar

class PaymentGatewayActivity : AppCompatActivity() {

    private enum class Step { SELECT, LOGIN, CARD, APPROVE }

    private lateinit var binding: ActivityPaymentGatewayBinding
    private lateinit var sessionManager: SessionManager
    private lateinit var countdown: PaymentCountdown
    private val paymentViewModel: PaymentViewModel by viewModels()

    private var bookingId: Long = -1L
    private var method = PaymentMethod.FPX
    private var currentBooking: BookingEntity? = null
    private var stepIndex = 0
    private var selectedProvider = 0
    private var expectedCode = ""

    private val banks = listOf(
        PaymentOption("Maybank2u", "", badge = "MBB", colorHex = "#A16207"),
        PaymentOption("CIMB Clicks", "", badge = "CIMB", colorHex = "#B91C1C"),
        PaymentOption("Public Bank", "", badge = "PBB", colorHex = "#9F1239"),
        PaymentOption("RHB Now", "", badge = "RHB", colorHex = "#0369A1"),
        PaymentOption("Bank Islam", "", badge = "BIMB", colorHex = "#7C2D12"),
        PaymentOption("Hong Leong Connect", "", badge = "HLB", colorHex = "#1D4ED8")
    )

    private val wallets = listOf(
        PaymentOption("Touch 'n Go eWallet", "", badge = "TNG", colorHex = "#1E40AF"),
        PaymentOption("GrabPay", "", badge = "GRAB", colorHex = "#15803D"),
        PaymentOption("MAE", "", badge = "MAE", colorHex = "#854D0E"),
        PaymentOption("Boost", "", badge = "BOOST", colorHex = "#BE123C")
    )

    private val steps: List<Step>
        get() = when (method) {
            PaymentMethod.FPX -> listOf(Step.SELECT, Step.LOGIN, Step.APPROVE)
            PaymentMethod.WALLET -> listOf(Step.SELECT, Step.APPROVE)
            PaymentMethod.CARD -> listOf(Step.CARD, Step.APPROVE)
        }

    private val providers: List<PaymentOption>
        get() = if (method == PaymentMethod.WALLET) wallets else banks

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPaymentGatewayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.applyStatusBarTopPadding()
        binding.btnGatewayNext.applyNavBarBottomMargin()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val keyboardHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            view.setPadding(0, 0, 0, keyboardHeight)
            insets
        }
        countdown = PaymentCountdown(binding.tvGatewayTimer) { paymentViewModel.releaseExpiredHolds() }

        sessionManager = SessionManager(this)
        bookingId = intent.getLongExtra(EXTRA_BOOKING_ID, -1L)
        method = PaymentMethod.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_METHOD) }
            ?: PaymentMethod.FPX
        if (bookingId == -1L || !sessionManager.isLoggedIn()) {
            finish()
            return
        }

        binding.toolbar.setNavigationOnClickListener { goBack() }
        onBackPressedDispatcher.addCallback(this) { goBack() }
        binding.btnGatewayNext.setOnClickListener { goNext() }
        setupCardPreview()

        paymentViewModel.getBooking(bookingId).observe(this) { booking ->
            if (booking == null ||
                booking.userId != sessionManager.getUserId() ||
                booking.status != BookingEntity.STATUS_PENDING_PAYMENT
            ) {
                finish()
                return@observe
            }
            currentBooking = booking
            countdown.start(booking.paymentDeadlineMillis)
            showStep()
        }

        paymentViewModel.isProcessing.observe(this) { updateNextButton() }

        paymentViewModel.paymentResult.observe(this) { result ->
            result ?: return@observe
            val message = when (result) {
                PaymentResult.SUCCESS -> "Payment successful!"
                PaymentResult.ALREADY_PAID -> "This booking has already been paid."
                PaymentResult.EXPIRED -> "Payment time has expired. Please book again."
                PaymentResult.NOT_ALLOWED -> "This booking cannot be paid."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            paymentViewModel.clearPaymentResult()
        }
    }

    private fun goBack() {
        if (paymentViewModel.isProcessing.value == true) return
        if (stepIndex > 0) {
            stepIndex--
            showStep()
        } else {
            finish()
        }
    }

    private fun goNext() {
        val error = validateStep()
        if (error != null) {
            binding.tvGatewayError.text = error
            binding.tvGatewayError.visibility = View.VISIBLE
            return
        }
        if (steps[stepIndex] == Step.APPROVE) {
            binding.tvGatewayError.visibility = View.GONE
            paymentViewModel.pay(bookingId, sessionManager.getUserId(), methodLabel())
        } else {
            stepIndex++
            if (steps[stepIndex] == Step.APPROVE) prepareApproval()
            showStep()
        }
    }

    private fun validateStep(): String? {
        return when (steps[stepIndex]) {
            Step.SELECT -> {
                val mobile = binding.etMobile.text.toString()
                if (method == PaymentMethod.WALLET && !isValidPhoneDigits(mobile)) {
                    PHONE_ERROR_MESSAGE
                } else {
                    null
                }
            }
            Step.LOGIN -> {
                val username = binding.etUsername.text.toString().trim()
                val password = binding.etPassword.text.toString()
                binding.etPassword.setText("")
                when {
                    username.isEmpty() || password.isEmpty() -> "Enter your username and password."
                    username.equals("fail", ignoreCase = true) -> "Login declined. Please try again."
                    else -> null
                }
            }
            Step.CARD -> validateCard()
            Step.APPROVE -> {
                if (binding.etCode.text.toString() != expectedCode) {
                    binding.etCode.setText("")
                    "Incorrect code. Payment was not made."
                } else {
                    null
                }
            }
        }
    }

    private fun validateCard(): String? {
        val number = digitsOnly(binding.etCardNumber.text.toString())
        val expiry = binding.etCardExpiry.text.toString()
        return when {
            binding.etCardName.text.toString().isBlank() -> "Enter the cardholder name."
            number.length != 16 -> "Enter the 16-digit card number."
            !Regex("(0[1-9]|1[0-2])/[0-9]{2}").matches(expiry) -> "Enter the expiry month and year, for example 12/29."
            isExpired(expiry) -> "This card has expired. Enter a later date, for example 12/29."
            binding.etCardCvv.text.toString().length != 3 -> "Enter the 3-digit CVV."
            number.endsWith("0000") -> "Card declined. Please use another card."
            else -> null
        }
    }

    private fun isExpired(expiry: String): Boolean {
        val month = expiry.substring(0, 2).toInt()
        val year = 2000 + expiry.substring(3).toInt()
        val now = Calendar.getInstance()
        return year * 12 + month < now.get(Calendar.YEAR) * 12 + now.get(Calendar.MONTH) + 1
    }

    private fun prepareApproval() {
        binding.etCode.setText("")
        expectedCode = if (method == PaymentMethod.WALLET) {
            TEST_PIN
        } else {
            (100000..999999).random().toString()
        }
    }

    private fun methodLabel(): String = when (method) {
        PaymentMethod.FPX -> "FPX (${providers[selectedProvider].title})"
        PaymentMethod.WALLET -> "E-Wallet (${providers[selectedProvider].title})"
        PaymentMethod.CARD -> "Credit / Debit Card"
    }

    private fun showStep() {
        val booking = currentBooking ?: return
        val step = steps[stepIndex]
        val amount = sessionManager.formatMyrReference(booking.totalPriceMyr)

        binding.tvGatewayError.visibility = View.GONE
        binding.layoutSelect.visibility = if (step == Step.SELECT) View.VISIBLE else View.GONE
        binding.layoutLogin.visibility = if (step == Step.LOGIN) View.VISIBLE else View.GONE
        binding.layoutCardForm.visibility = if (step == Step.CARD) View.VISIBLE else View.GONE
        binding.layoutApprove.visibility = if (step == Step.APPROVE) View.VISIBLE else View.GONE

        binding.toolbar.title = when {
            method == PaymentMethod.CARD && step == Step.APPROVE -> "Card Verification"
            method == PaymentMethod.CARD -> "Credit / Debit Card"
            step == Step.LOGIN -> "FPX Login"
            step == Step.APPROVE -> "Approve Payment"
            method == PaymentMethod.WALLET -> "E-Wallet Payment"
            else -> "FPX Online Banking"
        }

        showStepIndicator()
        when (step) {
            Step.SELECT -> showProviders()
            Step.LOGIN -> binding.tvBankBanner.text =
                "DriveGo FPX Payment\nBank: ${providers[selectedProvider].title}\nAmount: $amount"
            Step.CARD -> Unit
            Step.APPROVE -> showApproval(booking, amount)
        }
        updateNextButton()
    }

    private fun showStepIndicator() {
        val labels = when (method) {
            PaymentMethod.FPX -> listOf("1  Bank", "2  Login", "3  Approve")
            PaymentMethod.WALLET -> listOf("1  Wallet", "2  PIN")
            PaymentMethod.CARD -> listOf("1  Card", "2  OTP")
        }
        listOf(binding.tvStep1, binding.tvStep2, binding.tvStep3).forEachIndexed { index, view ->
            view.visibility = if (index < labels.size) View.VISIBLE else View.GONE
            if (index < labels.size) styleStep(view, labels[index], index <= stepIndex)
        }
    }

    private fun styleStep(view: TextView, label: String, isReached: Boolean) {
        view.text = label
        view.setTextColor(
            ContextCompat.getColor(this, if (isReached) R.color.primary else R.color.text_secondary)
        )
        view.background.mutate().setTint(
            ContextCompat.getColor(this, if (isReached) R.color.bg_banner else R.color.divider)
        )
    }

    private fun showProviders() {
        val isWallet = method == PaymentMethod.WALLET
        binding.tvSelectTitle.text = if (isWallet) "Choose E-Wallet" else "Select Your Bank"
        binding.layoutMobile.visibility = if (isWallet) View.VISIBLE else View.GONE
        binding.layoutProviders.showPaymentOptions(providers, selectedProvider) { index ->
            selectedProvider = index
            showProviders()
            updateNextButton()
        }
    }

    private fun showApproval(booking: BookingEntity, amount: String) {
        binding.tvSimulatedCode.text = when (method) {
            PaymentMethod.FPX -> "SMS TAC: $expectedCode"
            PaymentMethod.WALLET -> "Payment PIN: $expectedCode"
            PaymentMethod.CARD -> "Card OTP: $expectedCode"
        }
        binding.tvCodeLabel.text = when (method) {
            PaymentMethod.FPX -> "Enter 6-Digit TAC Code"
            PaymentMethod.WALLET -> "Enter 6-Digit Payment PIN"
            PaymentMethod.CARD -> "Enter 6-Digit OTP"
        }
        binding.tvApproveSummary.text = buildString {
            append("Pay to: DriveGo Car Rental\n")
            append("Booking: #${booking.bookingId} • ${booking.carTitle}\n")
            append("Method: ${methodLabel()}")
        }
        binding.tvApproveAmount.text = amount
    }

    private fun updateNextButton() {
        val booking = currentBooking
        val isProcessing = paymentViewModel.isProcessing.value == true
        binding.btnGatewayNext.isEnabled = booking != null && !isProcessing
        if (booking == null) return
        val amount = sessionManager.formatMyrReference(booking.totalPriceMyr)
        binding.btnGatewayNext.text = when {
            isProcessing -> "Processing payment..."
            steps[stepIndex] == Step.APPROVE -> "Approve & Pay $amount"
            steps[stepIndex] == Step.LOGIN -> "Login & Request TAC"
            steps[stepIndex] == Step.CARD -> "Continue • $amount"
            method == PaymentMethod.WALLET -> "Continue to PIN"
            else -> "Continue to Login"
        }
    }

    private fun setupCardPreview() {
        formatWhileTyping(binding.etCardName) { it }
        formatWhileTyping(binding.etCardNumber, ::formatCardNumber)
        formatWhileTyping(binding.etCardExpiry, ::formatExpiry)
        updateCardPreview()
    }

    private fun formatWhileTyping(field: EditText, format: (String) -> String) {
        field.addTextChangedListener(object : TextWatcher {
            private var isFormatting = false

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (s == null || isFormatting) return
                val typed = s.toString()
                val formatted = format(typed)
                if (typed != formatted) {
                    val charactersAfterCursor = typed.length - field.selectionStart.coerceAtLeast(0)
                    isFormatting = true
                    s.replace(0, s.length, formatted)
                    isFormatting = false
                    field.setSelection((s.length - charactersAfterCursor).coerceIn(0, s.length))
                }
                updateCardPreview()
            }
        })
    }

    private fun updateCardPreview() {
        val number = digitsOnly(binding.etCardNumber.text.toString()).padEnd(16, '•').chunked(4).joinToString("  ")
        val name = binding.etCardName.text.toString().ifBlank { "Cardholder Name" }
        val expiry = binding.etCardExpiry.text.toString().ifBlank { "MM/YY" }
        binding.tvCardPreview.text = "CARD\n\n$number\n\n$name   $expiry"
    }

    override fun onDestroy() {
        countdown.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BOOKING_ID = "extra_booking_id"
        const val EXTRA_METHOD = "extra_method"
        private const val TEST_PIN = "123456"
    }
}

internal fun digitsOnly(text: String): String = text.filter { it in '0'..'9' }

internal fun formatCardNumber(text: String): String =
    digitsOnly(text).take(16).chunked(4).joinToString(" ")

internal fun formatExpiry(text: String): String {
    var digits = digitsOnly(text)
    if (digits.length == 1 && digits[0] > '1') digits = "0$digits"
    digits = digits.take(4)
    return if (digits.length > 2) digits.take(2) + "/" + digits.drop(2) else digits
}
