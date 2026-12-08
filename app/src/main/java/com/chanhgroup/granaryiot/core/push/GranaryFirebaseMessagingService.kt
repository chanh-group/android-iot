package com.chanhgroup.granaryiot.core.push

import com.chanhgroup.granaryiot.AppContainer
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GranaryFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val container = AppContainer.getInstance(applicationContext)
        serviceScope.launch {
            container.pushRegistrationManager.registerWithToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        AlertNotificationHelper.showNotification(applicationContext, message.data)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
