package com.utem.drivego.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.utem.drivego.R
import com.utem.drivego.data.local.AppDatabase
import com.utem.drivego.data.local.entity.BookingEntity
import com.utem.drivego.ui.booking.BookingHistoryActivity
import java.util.concurrent.TimeUnit

/**
 * Module 4 (Member 4): Background Task using AndroidX WorkManager (CoroutineWorker)
 * Periodically scans active rentals in Room Database:
 * 1. Auto-updates expired active bookings to OVERDUE and sends an alert notification.
 * 2. Sends return reminder notifications for bookings due within 24 hours.
 * 3. Supports on-demand execution for live demonstration during Week 14 presentation.
 */
class RentalReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val database = AppDatabase.getInstance(applicationContext)
        val bookingDao = database.bookingDao()
        val isManualCheck = inputData.getBoolean(KEY_MANUAL_CHECK, false)

        val now = System.currentTimeMillis()
        val twentyFourHoursMillis = TimeUnit.HOURS.toMillis(24)

        val activeBookings = bookingDao.getActiveBookingsSync()
        var overdueCount = 0
        var dueSoonCount = 0

        for (booking in activeBookings) {
            when {
                booking.returnDateMillis < now -> {
                    bookingDao.updateBookingStatus(booking.bookingId, BookingEntity.STATUS_OVERDUE)
                    overdueCount++
                    sendNotification(
                        notificationId = 2000 + booking.bookingId.toInt(),
                        title = "Rental Overdue: ${booking.carTitle}",
                        message = "Plate ${booking.plateNo} is past its return date. Please return the vehicle immediately."
                    )
                }

                booking.returnDateMillis - now <= twentyFourHoursMillis -> {
                    dueSoonCount++
                    sendNotification(
                        notificationId = 3000 + booking.bookingId.toInt(),
                        title = "Return Reminder: ${booking.carTitle}",
                        message = "Your rental (${booking.plateNo}) is due back within 24 hours at ${booking.pickupLocation}."
                    )
                }
            }
        }

        // If user triggered a manual check and no urgent alerts fired, show a confirmation summary
        if (isManualCheck && overdueCount == 0 && dueSoonCount == 0) {
            val summary = if (activeBookings.isEmpty()) {
                "Background check complete: No active car rentals right now."
            } else {
                "Background check complete: ${activeBookings.size} active rental(s) are on schedule."
            }
            sendNotification(
                notificationId = 1001,
                title = "DriveGo Rental Monitor",
                message = summary
            )
        }

        return Result.success()
    }

    private fun sendNotification(notificationId: Int, title: String, message: String) {
        createNotificationChannel()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        val intent = Intent(applicationContext, BookingHistoryActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_car_sedan)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Rental Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Background notifications for car return reminders and overdue alerts."
            }
            val manager =
                applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "drivego_rental_reminders"
        private const val PERIODIC_WORK_NAME = "drivego_periodic_rental_check"
        private const val KEY_MANUAL_CHECK = "manual_check"

        fun schedulePeriodicCheck(context: Context) {
            val request = PeriodicWorkRequestBuilder<RentalReminderWorker>(
                15, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runImmediateCheck(context: Context, isManual: Boolean = true) {
            val request = OneTimeWorkRequestBuilder<RentalReminderWorker>()
                .setInputData(workDataOf(KEY_MANUAL_CHECK to isManual))
                .build()

            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }
    }
}
