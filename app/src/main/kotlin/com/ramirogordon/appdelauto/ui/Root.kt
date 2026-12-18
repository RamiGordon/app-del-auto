package com.ramirogordon.appdelauto.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ramirogordon.appdelauto.MainViewModel
import com.ramirogordon.appdelauto.domain.CarState
import com.ramirogordon.appdelauto.today
import kotlinx.coroutines.launch

@Composable
fun AppRoot(requestedRoute: String?, onRouteHandled: () -> Unit, vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state
    if (s == null) OnboardingScreen(vm::createVehicle) else MainApp(s, vm, requestedRoute, onRouteHandled)
}

private val tabs = listOf("home", "service", "gastos", "papeles")

@Composable
private fun MainApp(s: CarState, vm: MainViewModel, requestedRoute: String?, onRouteHandled: () -> Unit) {
    val today = today()
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // ALT-07: al terminar el alta se pide el permiso de avisos, una sola vez por instalación.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var screen by rememberSaveable { mutableStateOf("home") }
    var back by rememberSaveable { mutableStateOf("home") }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notify: (String) -> Unit = { message ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    val go: (String) -> Unit = { dest ->
        if (dest !in tabs) back = if (screen in tabs) screen else back
        screen = dest
    }
    val isTab = screen in tabs

    // AVI-04: tocar una notificación abre el detalle de ese pendiente.
    LaunchedEffect(requestedRoute) {
        if (requestedRoute != null) {
            sheet = null
            go(requestedRoute)
            onRouteHandled()
        }
    }

    BackHandler(enabled = sheet == null && screen != "home") { screen = if (isTab) "home" else back }

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (isTab) {
                NavigationBar(containerColor = Color.White) {
                    TabItem("Inicio", Icons.Filled.Home, screen == "home") { go("home") }
                    TabItem("Service", Icons.Filled.Build, screen == "service") { go("service") }
                    NavigationBarItem(
                        selected = false,
                        onClick = { sheet = Sheet.Menu },
                        icon = {
                            Box(Modifier.size(52.dp).clip(CircleShape).background(Yellow), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, contentDescription = "Cargar algo", tint = Ink)
                            }
                        },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent),
                    )
                    TabItem("Gastos", Icons.AutoMirrored.Filled.List, screen == "gastos") { go("gastos") }
                    TabItem("Papeles", Icons.Filled.DateRange, screen == "papeles") { go("papeles") }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when {
                screen == "home" -> HomeScreen(s, today, { sheet = it }, go)
                screen == "service" -> ServiceScreen(s, today, go)
                screen == "gastos" -> ExpensesScreen(s, today) { sheet = Sheet.EditExpense(it) }
                screen == "papeles" -> DocsScreen(s, today, go)
                screen == "alerts" -> AlertsScreen(s, today, { screen = back }, go)
                screen == "profile" -> ProfileScreen(s, vm::mutate, { screen = back }, vm::eraseAll)
                screen.startsWith("svc:") -> ServiceDetailScreen(s, screen.removePrefix("svc:"), today, vm::mutate, notify, { screen = back }) { sheet = it }
                screen.startsWith("doc:") -> DocDetailScreen(s, screen.removePrefix("doc:"), today, vm::mutate, notify, { screen = back }) { sheet = it }
            }
        }
    }

    sheet?.let { current ->
        SheetHost(current, s, today, vm::mutate, notify, { sheet = it }, { sheet = null })
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Ink, selectedTextColor = Ink, indicatorColor = Yellow,
            unselectedIconColor = Muted, unselectedTextColor = Muted,
        ),
    )
}
