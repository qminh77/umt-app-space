package com.example.csvc_umt

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.csvc_umt.app.AppViewModel
import com.example.csvc_umt.app.UmtSpaceApp
import com.example.csvc_umt.core.ui.Appearance
import com.example.csvc_umt.core.ui.UmtSpaceTheme
import com.example.csvc_umt.feature.account.AccountViewModel
import com.example.csvc_umt.feature.notifications.InboxAlerts

class BookingActivity : AppCompatActivity() {
    private var openInbox by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveInboxIntent(intent)
    }

    private fun receiveInboxIntent(intent: Intent) {
        if (intent.action == InboxAlerts.OPEN_INBOX) {
            openInbox = true
            intent.action = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiveInboxIntent(intent)
        enableEdgeToEdge()
        val container = (application as UmtSpaceApplication).container
        val factory =
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {

                    @Suppress("UNCHECKED_CAST")
                    return when (modelClass) {
                        AppViewModel::class.java ->
                            AppViewModel(container.sessions, container.accounts)
                        AccountViewModel::class.java ->
                            AccountViewModel(container.accounts, container.sessions)
                        else -> error("Unknown ViewModel")
                    }
                        as T
                }
            }
        val preferences = getSharedPreferences("display_preferences", MODE_PRIVATE)
        setContent {
            var appearance by remember {
                val stored = preferences.getString("appearance", null)
                mutableStateOf(Appearance.entries.find { it.name == stored } ?: Appearance.SYSTEM)
            }
            val dark =
                when (appearance) {
                    Appearance.SYSTEM -> isSystemInDarkTheme()
                    Appearance.LIGHT -> false
                    Appearance.DARK -> true
                }
            SideEffect {
                val transparent = android.graphics.Color.TRANSPARENT
                val style =
                    if (dark) SystemBarStyle.dark(transparent)
                    else SystemBarStyle.light(transparent, android.graphics.Color.BLACK)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            UmtSpaceTheme(darkTheme = dark) {
                val appViewModel: AppViewModel = viewModel(factory = factory)
                val account: AccountViewModel = viewModel(factory = factory)
                UmtSpaceApp(
                    appViewModel, container, account, appearance,
                    openInbox = openInbox, inboxOpened = { openInbox = false },
                ) { selected ->
                    appearance = selected
                    preferences.edit().putString("appearance", selected.name).apply()
                }
            }
        }
    }
}
