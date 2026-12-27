package com.notchflow.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Receives incoming SMS broadcasts and looks for a likely one-time password.
 *
 * The receiver does not send or upload SMS content anywhere. When an OTP is
 * detected, it sends a package-scoped broadcast for the app's own components.
 */
class OtpSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (_: Exception) {
            return
        }

        if (messages.isNullOrEmpty()) return

        val fullMessage = messages.joinToString(separator = "") {
            it.messageBody.orEmpty()
        }.trim()

        if (fullMessage.isBlank()) return

        val otp = findOtp(fullMessage) ?: return
        val sender = messages.firstOrNull()?.originatingAddress.orEmpty()

        val otpIntent = Intent(ACTION_OTP_RECEIVED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_OTP, otp)
            putExtra(EXTRA_MESSAGE, fullMessage)
            putExtra(EXTRA_SENDER, sender)
        }

        context.sendBroadcast(otpIntent)
    }

    private fun findOtp(message: String): String? {
        // Prefer a code near common OTP-related words to avoid matching
        // unrelated numbers such as dates, phone numbers, or transaction IDs.
        val keywordPattern = Regex(
            pattern = """(?i)(?:otp|one[\s-]?time\s+(?:password|code)|verification\s+code|security\s+code|passcode)[^\d]{0,30}(\d{4,8})"""
        )

        keywordPattern.find(message)?.groupValues?.getOrNull(1)?.let {
            return it
        }

        // Fallback: accept a standalone 4–8 digit code only when the SMS
        // contains a recognizable verification/security keyword.
        val hasOtpKeyword = Regex(
            pattern = """(?i)\b(otp|verify|verification|authentication|security code|passcode)\b"""
        ).containsMatchIn(message)

        if (!hasOtpKeyword) return null

        return Regex("""(?<!\d)\d{4,8}(?!\d)""")
            .find(message)
            ?.value
    }

    companion object {
        const val ACTION_OTP_RECEIVED = "com.notchflow.app.OTP_RECEIVED"
        const val EXTRA_OTP = "otp"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_SENDER = "sender"
    }
}
