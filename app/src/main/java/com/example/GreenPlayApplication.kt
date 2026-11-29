package com.example

import android.app.Application
import com.example.data.GreenPlayDatabase
import com.example.data.VideoRepository
import com.example.security.DeviceSecurityChecker
import com.example.security.KeystoreKeyManager
import com.example.security.SecurePreferencesManager
import com.example.security.SecurityPosture

class AppContainer(application: Application) {
    val securePreferences = SecurePreferencesManager(application)
    val keystoreKeyManager = KeystoreKeyManager(application, securePreferences.sharedPreferences)
    val database = GreenPlayDatabase.create(application, keystoreKeyManager)
    val repository = VideoRepository(application, database.greenPlayDao(), securePreferences)

    fun evaluateSecurityPosture(application: Application): SecurityPosture {
        return DeviceSecurityChecker.evaluate(
            context = application,
            keystoreActive = keystoreKeyManager.isKeystoreKeyPresent()
        )
    }
}

class GreenPlayApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
