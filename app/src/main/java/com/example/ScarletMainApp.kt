package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class ScarletMainApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureFirebaseInitialized(this)
    }

    companion object {
        @Synchronized
        fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
            val appContext = context.applicationContext ?: context
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                return runCatching { FirebaseApp.getInstance() }.getOrNull()
            }
            val defaultInit = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
            if (defaultInit != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
                return runCatching { FirebaseApp.getInstance() }.getOrNull()
            }
            return try {
                val options = FirebaseOptions.Builder()
                    .setProjectId(appContext.getString(R.string.scarlet_firebase_project_id))
                    .setApplicationId(appContext.getString(R.string.scarlet_firebase_app_id))
                    .setApiKey(appContext.getString(R.string.scarlet_firebase_api_key))
                    .setGcmSenderId(appContext.getString(R.string.scarlet_firebase_project_number))
                    .setStorageBucket(appContext.getString(R.string.scarlet_firebase_storage_bucket))
                    .build()
                FirebaseApp.initializeApp(appContext, options)
            } catch (e: Exception) {
                Log.e("ScarletMainApp", "Firebase fallback initialization failed", e)
                null
            }
        }
    }
}
