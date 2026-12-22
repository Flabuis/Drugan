package kz.kana.pomoshnik

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.kana.pomoshnik.ui.AppViewModel
import kz.kana.pomoshnik.ui.ExpensesScreen
import kz.kana.pomoshnik.ui.PomoshnikTheme
import kz.kana.pomoshnik.ui.RemindersScreen
import kz.kana.pomoshnik.ui.TodayScreen

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        kz.kana.pomoshnik.update.Updater.init(this)
        setContent {
            androidx.compose.runtime.LaunchedEffect(Unit) { kz.kana.pomoshnik.update.Updater.checkInBackground() }
            PomoshnikTheme {
                val vm: AppViewModel = viewModel()
                var tab by rememberSaveable { mutableIntStateOf(0) }
                val snackbar = remember { SnackbarHostState() }
                val msgScope = androidx.compose.runtime.rememberCoroutineScope()

                val permLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (!granted) {
                        // без разрешения уведомления не придут
                    }
                }
                val askNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == 0,
                                onClick = { tab = 0 },
                                icon = { Icon(Icons.Filled.Home, null) },
                                label = { Text("Сегодня") },
                            )
                            NavigationBarItem(
                                selected = tab == 1,
                                onClick = { tab = 1 },
                                icon = { Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_tab_wallet), null) },
                                label = { Text("Счёт") },
                            )
                            NavigationBarItem(
                                selected = tab == 2,
                                onClick = { tab = 2 },
                                icon = { Icon(Icons.Filled.Notifications, null) },
                                label = { Text("Напоминалки") },
                            )
                        }
                    },
                ) { padding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .imePadding()
                    ) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                (fadeIn() + scaleIn(
                                    spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
                                    initialScale = 0.94f,
                                )).togetherWith(fadeOut())
                            },
                            label = "tabs",
                        ) { t ->
                            when (t) {
                                0 -> TodayScreen(
                                    vm,
                                    onOpenExpenses = { tab = 1 },
                                    onOpenReminders = { tab = 2 },
                                    onMessage = { msg -> msgScope.launch { snackbar.showSnackbar(msg) } },
                                )
                                1 -> ExpensesScreen(vm, snackbar)
                                else -> RemindersScreen(vm, snackbar, onNeedPermission = askNotifications)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // кнопка "Готово" в уведомлении могла поменять список
        val vm = ViewModelProvider(this)[AppViewModel::class.java]
        vm.reloadReminders()
        vm.refreshWeather(force = false)
        lifecycleScope.launch { kz.kana.pomoshnik.update.Updater.checkInBackground() }
    }
}
