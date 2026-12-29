package com.example.appdrawer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.data.StockDrawerInterceptorStore
import com.example.appdrawer.ui.AppDrawerScreen
import com.example.appdrawer.ui.DrawerDialog
import com.example.appdrawer.ui.DrawerViewModel
import com.example.appdrawer.ui.theme.AppDrawerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: DrawerViewModel

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                viewModel.exportBackupToUri(uri).fold(
                    onSuccess = { message ->
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                    },
                    onFailure = { error ->
                        Toast.makeText(
                            this@MainActivity,
                            error.message ?: "Failed to export backup.",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                )
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                viewModel.readBackupFromUri(uri).fold(
                    onSuccess = { backup ->
                        viewModel.showDialog(DrawerDialog.ConfirmImportBackup(backup))
                    },
                    onFailure = { error ->
                        Toast.makeText(
                            this@MainActivity,
                            error.message ?: "Failed to read backup file.",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                )
            }
        }
    }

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
            ViewModelProvider.AndroidViewModelFactory.getInstance(application),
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
            ContextCompat.RECEIVER_EXPORTED,
        )

        handleLaunchIntent(intent)

        setContent {
            AppDrawerTheme {
                AppDrawerScreen(
                    viewModel = viewModel,
                    onDismissDrawer = {
                        StockDrawerInterceptorStore.markAppDrawerDismissed()
                        finishAndRemoveTask()
                        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                    },
                    onAppLaunched = {
                        StockDrawerInterceptorStore.markAppDrawerDismissed()
                        finishAndRemoveTask()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        val action = launchIntent?.getStringExtra(EXTRA_BACKUP_ACTION) ?: return
        launchIntent.removeExtra(EXTRA_BACKUP_ACTION)
        viewModel.showDialog(DrawerDialog.Settings)
        when (action) {
            BACKUP_ACTION_EXPORT -> {
                runCatching {
                    exportBackupLauncher.launch(DrawerBackupCodec.defaultBackupFileName())
                }.onFailure {
                    Toast.makeText(
                        this,
                        "No file picker available on this device.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }

            BACKUP_ACTION_IMPORT -> {
                runCatching {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }.onFailure {
                    Toast.makeText(
                        this,
                        "No file picker available on this device.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        StockDrawerInterceptorStore.setAppDrawerForeground(true)
        viewModel.refreshApps()
        viewModel.refreshNotificationAccess()
        viewModel.refreshAccessibilityAccess()
    }

    override fun onPause() {
        StockDrawerInterceptorStore.setAppDrawerForeground(false)
        super.onPause()
    }

    override fun onDestroy() {
        StockDrawerInterceptorStore.setAppDrawerForeground(false)
        runCatching { unregisterReceiver(packageChangeReceiver) }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BACKUP_ACTION = "com.example.appdrawer.EXTRA_BACKUP_ACTION"
        const val BACKUP_ACTION_EXPORT = "export"
        const val BACKUP_ACTION_IMPORT = "import"
    }
}
