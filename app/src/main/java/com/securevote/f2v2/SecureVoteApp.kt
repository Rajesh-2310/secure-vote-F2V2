package com.securevote.f2v2

import android.app.Application
import com.google.firebase.FirebaseApp

class SecureVoteApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
    }
}
