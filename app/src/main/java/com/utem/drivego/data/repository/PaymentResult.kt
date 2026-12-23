package com.utem.drivego.data.repository

enum class PaymentResult { SUCCESS, ALREADY_PAID, EXPIRED, NOT_ALLOWED }

enum class CancelResult { CANCELLED, REFUNDED, NOT_ALLOWED }
