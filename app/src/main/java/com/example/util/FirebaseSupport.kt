package com.example.util

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Firebase is optional: builds without google-services.json (for example the GitHub APK) run
 * fully offline instead of crashing. Cloud sync, sign-in and the AI companion light up only when
 * Firebase is configured.
 */
object FirebaseSupport {

    fun isConfigured(context: Context): Boolean = try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context) != null
        } else {
            true
        }
    } catch (e: Exception) {
        false
    }

    fun firestoreOrNull(context: Context, databaseId: String): FirebaseFirestore? =
        if (isConfigured(context)) runCatching { FirebaseFirestore.getInstance(databaseId) }.getOrNull() else null

    fun currentUserId(context: Context): String? =
        if (isConfigured(context)) runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() else null

    fun currentUserEmail(context: Context): String? =
        if (isConfigured(context)) runCatching { FirebaseAuth.getInstance().currentUser?.email }.getOrNull() else null

    fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id != 0) context.getString(id).takeIf { it.isNotBlank() } else null
    }
}
