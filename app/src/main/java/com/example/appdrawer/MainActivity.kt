package com.example.appdrawer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.appdrawer.ui.AppDrawerScreen
import com.example.appdrawer.ui.DrawerViewModel
import com.example.appdrawer.ui.theme.AppDrawerTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: DrawerViewModel

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            viewModel.refreshApps(clearIcons = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel = ViewModelProvider(
            this,
            ViewModelProvider.AndroidViewModelFactory.getInstance(application)
        )[DrawerViewModel::class.java]

        val packageFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            this,
            packageChangeReceiver,
            packageFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        setContent {
            AppDrawerTheme {
                AppDrawerScreen(
                    viewModel = viewModel,
                    onDismissDrawer = {
                        finishAndRemoveTask()
                        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                    },
                    onAppLaunched = {
                        finishAndRemoveTask()
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshApps()
        viewModel.refreshNotificationAccess()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageChangeReceiver) }
        super.onDestroy()
    }
}
