package com.chanhgroup.granaryiot.core.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.chanhgroup.granaryiot.MainActivity
import kotlin.math.abs

data class AlertPushPayload(
    val alertId: String?,
    val nodeId: String?,
    val transition: String?,
    val title: String,
    val body: String,
)

object AlertNotificationHelper {
    const val CHANNEL_ID = "granary_alerts"
    const val EXTRA_ALERT_ID = "extra_alert_id"
    const val EXTRA_NODE_ID = "extra_node_id"
    const val EXTRA_TRANSITION = "extra_transition"

    fun parsePayload(data: Map<String, String>): AlertPushPayload {
        val alertId = data["alert_id"]?.takeIf { it.isNotBlank() }
        val nodeId = data["node_id"]?.takeIf { it.isNotBlank() }
        val transition = data["transition"]?.takeIf { it.isNotBlank() }

        val nodeLabel = nodeId ?: "kho lương thực"
        val (title, body) = when (transition) {
            "opened" -> "Cảnh báo mới tại $nodeLabel" to "Phát hiện sự cố mới. Mở ứng dụng để kiểm tra và xác nhận."
            "acknowledged" -> "Cảnh báo tại $nodeLabel đã xác nhận" to "Một quản trị viên/nhân viên đã xác nhận cảnh báo."
            "resolved" -> "Cảnh báo tại $nodeLabel đã hồi phục" to "Chỉ số đã trở lại ngưỡng an toàn."
            else -> "Cập nhật cảnh báo kho" to "Mở ứng dụng để xem trạng thái cảnh báo mới nhất."
        }
        return AlertPushPayload(
            alertId = alertId,
            nodeId = nodeId,
            transition = transition,
            title = title,
            body = body,
        )
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Cảnh báo kho lương thực",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Thông báo realtime khi có cảnh báo độ ẩm, nhiệt độ hoặc khí"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showNotification(context: Context, data: Map<String, String>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val payload = parsePayload(data)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            payload.alertId?.let { putExtra(EXTRA_ALERT_ID, it) }
            payload.nodeId?.let { putExtra(EXTRA_NODE_ID, it) }
            payload.transition?.let { putExtra(EXTRA_TRANSITION, it) }
        }
        val notificationId = abs((payload.alertId ?: System.currentTimeMillis().toString()).hashCode())
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
