package sh.kettu.android.system

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import sh.kettu.android.app.KettuApplication

/**
 * Firebase Cloud Messaging service for end-to-end encrypted Kettu push notifications.
 * Receives high-priority data-only `sealed` envelopes, decrypts & verifies them via
 * [FcmPushController] (backed by `:kettu-kit`'s `PushOpener` and `PushHosts`), and posts
 * or withdraws native Android notifications even when the UI process was cold-started.
 */
class KettuFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        val app = applicationContext as? KettuApplication ?: return
        app.appModel.fcmPush.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data.isEmpty()) return
        val app = applicationContext as? KettuApplication ?: return
        app.appModel.fcmPush.handleIncomingDataMessage(data)
    }
}
