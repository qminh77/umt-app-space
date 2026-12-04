package com.example.csvc_umt

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.csvc_umt.ui.UiScreen
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    private lateinit var screenHost: ConstraintLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var bottomNavigation: BottomNavigationView
    private var currentScreen = UiScreen.HOME
    private val history = mutableListOf<UiScreen>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previewScreen = if (BuildConfig.DEBUG) {
            intent.getStringExtra(EXTRA_PREVIEW_SCREEN)?.let(UiScreen::fromRoute)
        } else null
        if (previewScreen == null) {
            startActivity(Intent(this, BookingActivity::class.java))
            finish()
            return
        }
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        screenHost = findViewById(R.id.screenHost)
        toolbar = findViewById(R.id.toolbar)
        bottomNavigation = findViewById(R.id.bottomNavigation)
        applyWindowInsets()
        configureNavigation()

        val savedRoute = savedInstanceState?.getString(STATE_SCREEN)
        val restoredScreen = savedRoute?.let(UiScreen::fromRoute) ?: UiScreen.HOME
        savedInstanceState?.getStringArrayList(STATE_HISTORY)?.forEach { route ->
            UiScreen.fromRoute(route)?.let(history::add)
        }
        showScreen(if (savedRoute == null) previewScreen else restoredScreen)
    }

    private fun configureNavigation() {
        toolbar.setNavigationOnClickListener { goBack() }
        bottomNavigation.setOnItemSelectedListener { item ->
            val screen = when (item.itemId) {
                R.id.nav_home -> UiScreen.HOME
                R.id.nav_rooms -> UiScreen.ROOMS
                R.id.nav_bookings -> UiScreen.BOOKINGS
                R.id.nav_account -> UiScreen.ACCOUNT
                else -> return@setOnItemSelectedListener false
            }
            history.clear()
            showScreen(screen)
            true
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goBack()
                }
            },
        )
    }

    private fun openScreen(screen: UiScreen) {
        if (screen == currentScreen) {
            return
        }
        history.add(currentScreen)
        showScreen(screen)
    }

    private fun showScreen(screen: UiScreen) {
        currentScreen = screen
        toolbar.setTitle(screen.title)
        screenHost.removeAllViews()
        val content = layoutInflater.inflate(screen.layout, screenHost, false)
        content.layoutParams = ConstraintLayout.LayoutParams(0, 0).apply {
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        }
        screenHost.addView(content)
        bindPreviewLinks(content)
        bottomNavigation.visibility = if (screen.tab == null) View.GONE else View.VISIBLE
        screen.tab?.let { bottomNavigation.menu.findItem(it).isChecked = true }
        val isMainTab = screen in MAIN_TABS
        toolbar.navigationIcon = if (isMainTab) {
            null
        } else {
            AppCompatResources.getDrawable(this, R.drawable.ic_back)
        }
        toolbar.navigationContentDescription = getString(R.string.back)
    }

    private fun bindPreviewLinks(view: View) {
        val tag = view.tag as? String
        if (tag != null && tag.startsWith(NAVIGATION_PREFIX)) {
            val target = UiScreen.fromRoute(tag.removePrefix(NAVIGATION_PREFIX))
            if (target != null) {
                view.setOnClickListener { openScreen(target) }
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                bindPreviewLinks(view.getChildAt(index))
            }
        }
    }

    private fun goBack() {
        if (history.isNotEmpty()) {
            showScreen(history.removeAt(history.lastIndex))
        } else if (currentScreen != UiScreen.HOME) {
            showScreen(UiScreen.HOME)
        } else {
            finish()
        }
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_SCREEN, currentScreen.route)
        outState.putStringArrayList(STATE_HISTORY, ArrayList(history.map { it.route }))
        super.onSaveInstanceState(outState)
    }

    companion object {
        const val EXTRA_PREVIEW_SCREEN = "ui_preview_screen"
        private const val STATE_SCREEN = "preview_screen"
        private const val STATE_HISTORY = "preview_history"
        private const val NAVIGATION_PREFIX = "nav:"
        private val MAIN_TABS = setOf(
            UiScreen.HOME,
            UiScreen.ROOMS,
            UiScreen.BOOKINGS,
            UiScreen.ACCOUNT,
        )
    }
}
