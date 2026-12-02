package vn.edu.d2cfb.customer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

@Serializable internal data class DeviceToken(val token: String)
@Serializable internal data class DeviceResult(val ok: Boolean)

internal interface PushApi {
    @POST("devices")
    suspend fun register(@Header("Authorization") authorization: String,
        @Body body: DeviceToken): DeviceResult

    @POST("devices/unregister")
    suspend fun unregister(@Header("Authorization") authorization: String,
        @Body body: DeviceToken): DeviceResult
}

internal data class OrderPushEvent(val orderId: String, val status: String)

internal object PushSettings {
    private const val NAME = "push_settings"
    private val _tokenUpdates = MutableStateFlow<String?>(null)
    val tokenUpdates = _tokenUpdates.asStateFlow()
    private val _orderEvents = MutableSharedFlow<OrderPushEvent>(extraBufferCapacity = 16)
    val orderEvents = _orderEvents.asSharedFlow()

    private fun store(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    fun setUser(context: Context, id: String) { store(context).edit().putString("user_id", id).apply() }
    fun clearUser(context: Context) { store(context).edit().remove("user_id").apply() }
    fun setPreferences(context: Context, enabled: Boolean, language: String) {
        store(context).edit().putBoolean("enabled", enabled).putString("language", language).apply()
    }
    fun saveToken(context: Context, token: String) {
        store(context).edit().putString("token", token).apply()
        _tokenUpdates.value = token
    }
    fun emitOrderEvent(orderId: String, status: String) {
        _orderEvents.tryEmit(OrderPushEvent(orderId, status))
    }
    fun token(context: Context): String? = store(context).getString("token", null)
    fun accepts(context: Context, userId: String): Boolean =
        store(context).getString("user_id", null) == userId && store(context).getBoolean("enabled", true)
    fun language(context: Context): String = store(context).getString("language", "VN") ?: "VN"
}

class OrderMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushSettings.saveToken(this, token)
        // shortcut: the session JWT stays in memory; sync in the active app or on the next login.
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val userId = data["userId"] ?: return
        val orderId = data["orderId"]?.takeIf { it.matches(Regex("[a-f0-9-]{36}")) } ?: return
        val status = data["status"] ?: return
        if (data["type"] != "ORDER" || !PushSettings.accepts(this, userId)) {
            Log.i("D2CFoodPush", "Order push ignored for inactive account or disabled setting")
            return
        }
        // Wake active Compose screens immediately to pull fresh REST data.
        PushSettings.emitOrderEvent(orderId, status)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val isNewMerchantOrder = status == "PENDING"
        val channelId = if (isNewMerchantOrder) "new_orders" else "orders"
        val channelName = if (isNewMerchantOrder) "D2C Food · Đơn mới (Quán)" else "D2C Food · Đơn hàng"
        val channel = NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            vibrationPattern = if (isNewMerchantOrder) longArrayOf(0, 400, 200, 400, 200, 400)
                else longArrayOf(0, 250, 150, 250)
            if (isNewMerchantOrder) {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val language = PushSettings.language(this)
        val title = if (isNewMerchantOrder) localizedUi("Đơn mới", language) else "D2C Food"
        val reason = if (status == "REJECTED") data["reason"]
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(200)?.takeIf { it.isNotEmpty() } else null
        val body = "#${orderId.take(8)} · ${localizedUi(orderStatusLabel(status), language)}" +
            (reason?.let { ": $it" } ?: "")
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(this, orderId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body).setContentIntent(pending)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isNewMerchantOrder) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_STATUS)
        if (isNewMerchantOrder) {
            builder.setFullScreenIntent(pending, true)
        }
        try {
            val notification = builder.build().apply {
                if (isNewMerchantOrder) flags = flags or Notification.FLAG_INSISTENT
            }
            manager.notify(orderId.hashCode(), notification)
            Log.i("D2CFoodPush", "Order notification displayed for $status")
        }
        catch (_: SecurityException) { /* permission was revoked after the check */ }
    }
}
