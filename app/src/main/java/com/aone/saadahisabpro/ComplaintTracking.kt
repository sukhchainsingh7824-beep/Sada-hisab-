package com.aone.saadahisabpro

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

/**
 * Creates an unguessable customer tracking token.
 * Store only tokenHash in the complaint record; send the raw token in the customer's link.
 */
object ComplaintTracking {
    fun newToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun sha256(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun trackingUrl(token: String, hostingBaseUrl: String): String {
        return hostingBaseUrl.trimEnd('/') + "/track.html?t=" + Uri.encode(token)
    }

    /** Opens the phone SMS composer with a pre-filled complaint update. User confirms sending. */
    fun composeSms(context: Context, mobile: String, complaintNo: String, trackingUrl: String) {
        val digits = mobile.filter { it.isDigit() }
        val address = if (digits.length == 10) "+91$digits" else digits
        val message = "A-One Refrigeration: Your complaint $complaintNo is registered. Track status: $trackingUrl"
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$address")).apply {
            putExtra("sms_body", message)
        }
        context.startActivity(intent)
    }

    fun composeWhatsApp(context: Context, mobile: String, complaintNo: String, trackingUrl: String) {
        val digits = mobile.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
        val message = "A-One Refrigeration\nComplaint: $complaintNo\nTrack your service: $trackingUrl"
        val uri = Uri.parse("https://wa.me/$digits?text=" + Uri.encode(message))
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}
