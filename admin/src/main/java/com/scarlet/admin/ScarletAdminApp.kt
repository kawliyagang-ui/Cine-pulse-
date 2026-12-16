package com.scarlet.admin

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class ScarletAdminApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setProjectId(getString(R.string.firebase_project_id))
                .setApplicationId(getString(R.string.firebase_app_id))
                .setApiKey(getString(R.string.firebase_api_key))
                .setGcmSenderId(getString(R.string.firebase_project_number))
                .setStorageBucket(getString(R.string.firebase_storage_bucket))
                .build()
            FirebaseApp.initializeApp(this, options)
        }
    }
}
