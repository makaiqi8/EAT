package com.mashangkaifan.eat

import android.app.Application
import androidx.work.Configuration

class EatTestApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration = Configuration.Builder().build()
}
