package com.deezi.revdex

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.deezi.revdex.scan.ScanMode
import com.deezi.revdex.ui.GarageScreen
import com.deezi.revdex.ui.HomeScreen
import com.deezi.revdex.ui.RevDexTheme
import com.deezi.revdex.ui.ScanScreen
import com.deezi.revdex.ui.ServiceEditScreen
import com.deezi.revdex.ui.SettingsScreen
import com.deezi.revdex.ui.VehicleEditScreen
import com.deezi.revdex.ui.VehicleScreen

class MainActivity : ComponentActivity() {
    private val openVehicle: MutableState<Long?> = mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        val app = application as RevDexApp
        setContent { RevDexTheme { AppNav(app, openVehicle) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_VEHICLE, 0L) ?: 0L
        if (id > 0) openVehicle.value = id
    }

    companion object {
        const val EXTRA_VEHICLE = "vehicleId"
    }
}

@Composable
private fun AppNav(app: RevDexApp, openVehicle: MutableState<Long?>) {
    val nav = rememberNavController()

    // Ask once for notification permission (Android 13+) so maintenance reminders can show.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !app.settings.notificationsAsked) {
            app.settings.notificationsAsked = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(openVehicle.value) {
        openVehicle.value?.let { nav.navigate("vehicle/$it"); openVehicle.value = null }
    }

    NavHost(nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                app,
                onScan = { nav.navigate("scan/CAR") },
                onScanVin = { nav.navigate("scan/VIN") },
                onGarage = { nav.navigate("garage/$it") },
                onVehicle = { nav.navigate("vehicle/$it") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable(
            "scan/{mode}?garageId={garageId}",
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType },
                navArgument("garageId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { e ->
            val mode = runCatching { ScanMode.valueOf(e.arguments?.getString("mode") ?: "CAR") }.getOrDefault(ScanMode.CAR)
            val gid = e.arguments?.getLong("garageId")?.takeIf { it > 0 }
            ScanScreen(
                app, mode, gid,
                onBack = { nav.popBackStack() },
                onOpenVehicle = { id -> nav.navigate("vehicle/$id") { popUpTo("scan/{mode}?garageId={garageId}") { inclusive = true } } },
                onEditDraft = { g -> nav.navigate("edit?garageId=${g ?: -1}") },
            )
        }
        composable("garage/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            GarageScreen(
                app, id,
                onBack = { nav.popBackStack() },
                onVehicle = { nav.navigate("vehicle/$it") },
                onScan = { nav.navigate("scan/CAR?garageId=$id") },
                onScanVin = { nav.navigate("scan/VIN?garageId=$id") },
                onAdd = { nav.navigate("edit?garageId=$id") },
            )
        }
        composable("vehicle/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            VehicleScreen(
                app, id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("edit?vehicleId=$id") },
                onAddService = { nav.navigate("service/$id") },
                onEditService = { sid -> nav.navigate("service/$id?serviceId=$sid") },
            )
        }
        composable(
            "edit?vehicleId={vehicleId}&garageId={garageId}",
            arguments = listOf(
                navArgument("vehicleId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("garageId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { e ->
            val vid = e.arguments?.getLong("vehicleId")?.takeIf { it > 0 }
            val gid = e.arguments?.getLong("garageId")?.takeIf { it > 0 }
            VehicleEditScreen(
                app, vid, gid,
                onBack = { nav.popBackStack() },
                onSaved = { id ->
                    if (vid != null) nav.popBackStack()
                    else nav.navigate("vehicle/$id") { popUpTo("home") }
                },
            )
        }
        composable(
            "service/{vehicleId}?serviceId={serviceId}",
            arguments = listOf(
                navArgument("vehicleId") { type = NavType.LongType },
                navArgument("serviceId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { e ->
            ServiceEditScreen(
                app, e.arguments!!.getLong("vehicleId"), e.arguments?.getLong("serviceId")?.takeIf { it > 0 },
                onBack = { nav.popBackStack() },
            )
        }
        composable("settings") { SettingsScreen(app, onBack = { nav.popBackStack() }) }
    }
}
