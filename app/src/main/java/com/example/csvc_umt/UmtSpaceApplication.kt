package com.example.csvc_umt

import android.app.Application
import com.example.csvc_umt.app.AppContainer

class UmtSpaceApplication : Application() {
    val container by lazy { AppContainer(this) }
}
