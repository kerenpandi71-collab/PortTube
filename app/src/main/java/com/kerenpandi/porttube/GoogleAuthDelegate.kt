package com.kerenpandi.porttube

import android.app.Activity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

/**
 * Helper login Google (OAuth) yang bisa dipakai Activity mana pun.
 * WAJIB dibuat sebagai property Activity (bukan lazy) supaya launcher
 * terdaftar sebelum activity RESUMED.
 */
class GoogleAuthDelegate(private val activity: AppCompatActivity) {

    private var callback: ((String?) -> Unit)? = null

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            try {
                val r = Identity.getAuthorizationClient(activity)
                    .getAuthorizationResultFromIntent(data)
                finishWith(r.accessToken)
            } catch (e: Exception) {
                finishWith(null)
            }
        } else {
            finishWith(null)
        }
    }

    /** Minta access token scope youtube.force-ssl. token null = gagal/dibatalkan. */
    fun requestToken(cb: (String?) -> Unit) {
        callback = cb
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(CommentsActivity.SCOPE_YOUTUBE)))
            .build()
        Identity.getAuthorizationClient(activity)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pi = result.pendingIntent
                    if (pi != null) {
                        launcher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        finishWith(null)
                    }
                } else {
                    finishWith(result.accessToken)
                }
            }
            .addOnFailureListener { finishWith(null) }
    }

    private fun finishWith(token: String?) {
        val cb = callback
        callback = null
        cb?.invoke(token)
    }
}
