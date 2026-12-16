package com.example.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.example.data.local.ScarletDatabase
import com.example.data.remote.ApiResponseParser
import com.example.data.remote.ScarletProxyApi
import com.example.data.repository.StreamingRepository
import com.example.data.repository.UserDataRepository
import com.example.ScarletMainApp
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "scarlet_prefs")

class ThemePreferencesStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val accentKey = stringPreferencesKey("accent_id")
    private val viewerNameKey = stringPreferencesKey("viewer_name")

    val themeModeFlow: Flow<String?> = context.themeDataStore.data.map { prefs ->
        prefs[themeKey]
    }

    val accentIdFlow: Flow<String?> = context.themeDataStore.data.map { prefs ->
        prefs[accentKey]
    }

    val viewerNameFlow: Flow<String> = context.themeDataStore.data.map { prefs ->
        prefs[viewerNameKey] ?: "Scarlet Cinema"
    }

    suspend fun savePreferences(themeMode: String, accentId: String) {
        context.themeDataStore.edit { prefs ->
            prefs[themeKey] = themeMode
            prefs[accentKey] = accentId
        }
    }

    suspend fun saveViewerName(name: String) {
        context.themeDataStore.edit { prefs ->
            prefs[viewerNameKey] = name.trim().ifBlank { "Scarlet Cinema" }.take(60)
        }
    }
}

object ServiceLocator {
    @Volatile
    private var okHttpClient: OkHttpClient? = null

    @Volatile
    private var proxyApi: ScarletProxyApi? = null

    @Volatile
    private var cachedDeviceId: String? = null

    fun provideOkHttpClient(): OkHttpClient {
        return okHttpClient ?: synchronized(this) {
            okHttpClient ?: OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(
                    HttpLoggingInterceptor().apply {
                        redactHeader("Authorization")
                        redactHeader("x-api-key")
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                )
                .build()
                .also { okHttpClient = it }
        }
    }

    fun provideProxyApi(): ScarletProxyApi {
        return proxyApi ?: synchronized(this) {
            proxyApi ?: Retrofit.Builder()
                .baseUrl("https://localhost/")
                .client(provideOkHttpClient())
                .build()
                .create(ScarletProxyApi::class.java)
                .also { proxyApi = it }
        }
    }

    fun provideFirestore(context: Context): FirebaseFirestore {
        val appContext = context.applicationContext
        val firebaseApp = ScarletMainApp.ensureFirebaseInitialized(appContext) ?: FirebaseApp.getInstance()
        val dbId = appContext.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(firebaseApp, dbId)
    }

    private fun getOrCreateDeviceId(context: Context): String {
        return cachedDeviceId ?: synchronized(this) {
            cachedDeviceId ?: run {
                val prefs = context.applicationContext.getSharedPreferences("scarlet_device", Context.MODE_PRIVATE)
                val existing = prefs.getString("device_id", null)
                if (!existing.isNullOrBlank()) {
                    existing
                } else {
                    val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    prefs.edit().putString("device_id", created).apply()
                    created
                }
            }.also { cachedDeviceId = it }
        }
    }

    fun provideUserDataRepository(context: Context): UserDataRepository {
        val appContext = context.applicationContext
        return UserDataRepository(
            db = provideFirestore(appContext),
            dao = ScarletDatabase.getInstance(appContext).scarletDao(),
            deviceId = getOrCreateDeviceId(appContext)
        )
    }

    fun provideStreamingRepository(context: Context): StreamingRepository {
        return StreamingRepository(
            api = provideProxyApi(),
            parser = ApiResponseParser(),
            userDataRepository = provideUserDataRepository(context)
        )
    }

    fun provideThemePreferences(context: Context): ThemePreferencesStore {
        return ThemePreferencesStore(context.applicationContext)
    }
}
