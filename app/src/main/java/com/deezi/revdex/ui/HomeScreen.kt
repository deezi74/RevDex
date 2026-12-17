package com.deezi.revdex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.DueInfo
import com.deezi.revdex.core.DueStatus
import com.deezi.revdex.data.Garage
import com.deezi.revdex.data.Reminder
import com.deezi.revdex.data.Vehicle
import kotlinx.coroutines.launch
import com.deezi.revdex.data.title
import com.deezi.revdex.data.subtitle

data class Attention(val vehicle: Vehicle, val reminder: Reminder, val due: DueInfo)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: RevDexApp,
    onScan: () -> Unit,
    onScanVin: () -> Unit,
    onGarage: (Long) -> Unit,
    onVehicle: (Long) -> Unit,
    onSettings: () -> Unit,
) {
    val dao = app.repo.dao
    val scope = rememberCoroutineScope()
    val garages by dao.garages().collectAsState(initial = emptyList())
    val scans by dao.scanCount().collectAsState(initial = 0)
    val allReminders by dao.allReminders().collectAsState(initial = emptyList())
    val vehicles by dao.allVehicles().collectAsState(initial = emptyList())
    val attention by produceState(initialValue = emptyList<Attention>(), allReminders, vehicles) {
        value = dao.ownedVehicles().flatMap { v ->
            val st = app.repo.status(v, dao.mileageNow(v.id), dao.servicesNow(v.id), dao.remindersNow(v.id))
            st.reminders.filter { it.second.status == DueStatus.OVERDUE || it.second.status == DueStatus.SOON }
                .map { Attention(v, it.first, it.second) }
        }.sortedBy { if (it.due.status == DueStatus.OVERDUE) 0 else 1 }
    }
    var newGarage by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RevDex", fontWeight = FontWeight.Black, letterSpacing = 1.sp) },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
        containerColor = Neon.Bg,
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Box(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)).background(Neon.Gradient)
                        .clickable(onClick = onScan).padding(20.dp)
                ) {
                    Column(Modifier.align(Alignment.CenterStart)) {
                        Text("SCAN A CAR", color = Color(0xFF0B1020), fontWeight = FontWeight.Black, fontSize = 28.sp)
                        Text("Point your camera at any vehicle", color = Color(0xFF0B1020).copy(alpha = 0.8f))
                    }
                    Icon(Icons.Filled.CameraAlt, null, tint = Color(0xFF0B1020), modifier = Modifier.align(Alignment.CenterEnd).size(56.dp))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmallAction(Icons.Filled.QrCodeScanner, "Scan VIN", Modifier.weight(1f), onScanVin)
                    Stat("$scans", "scanned", Modifier.weight(1f))
                    Stat("${vehicles.size}", "saved", Modifier.weight(1f))
                }
            }
            if (attention.isNotEmpty()) {
                item { SectionTitle("Needs attention") }
                items(attention.take(6), key = { it.reminder.id }) { a ->
                    Row(
                        Modifier.fillMaxWidth().panel().clickable { onVehicle(a.vehicle.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(statusColor(a.due.status)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${a.reminder.title} · ${a.vehicle.title}", fontWeight = FontWeight.SemiBold)
                            Text(Fmt.due(a.due), color = statusColor(a.due.status), fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Garages", Modifier.weight(1f))
                    TextButton(onClick = { newGarage = true }) { Icon(Icons.Filled.Add, null); Text("New") }
                }
            }
            items(garages, key = { it.id }) { g ->
                Row(Modifier.fillMaxWidth().panel().clickable { onGarage(g.id) }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (g.kind) { Garage.KIND_SPOTTED -> Icons.Filled.TravelExplore; Garage.KIND_WISHLIST -> Icons.Filled.Favorite; else -> Icons.Filled.DirectionsCar },
                        null, tint = Neon.Cyan, modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium)
                        Text(kindLabel(g.kind), color = Neon.Muted, fontSize = 12.sp)
                    }
                    Text("${g.count}", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Neon.Violet)
                }
            }
            item {
                Text(
                    "Car details come from NHTSA's free vPIC and recall databases. Your garage stays on this phone.",
                    color = Neon.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (newGarage) GarageDialog(
        title = "New garage", initialName = "", initialKind = Garage.KIND_OWNED,
        onDismiss = { newGarage = false },
        onSave = { name, kind -> scope.launch { dao.insert(Garage(name = name, kind = kind)) }; newGarage = false },
    )
}

fun kindLabel(kind: String) = when (kind) {
    Garage.KIND_SPOTTED -> "Cars you scanned out in the world"
    Garage.KIND_WISHLIST -> "Dream cars"
    else -> "Cars you own · maintenance tracking"
}

@Composable
fun GarageDialog(title: String, initialName: String, initialKind: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var kind by remember { mutableStateOf(initialKind) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledField("Name", name) { name = it.take(40) }
                Dropdown(
                    "Type",
                    listOf(Garage.KIND_OWNED to "My cars (maintenance)", Garage.KIND_WISHLIST to "Dream cars", Garage.KIND_SPOTTED to "Spotted cars"),
                    kind, Modifier.fillMaxWidth(),
                ) { kind = it }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), kind) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = Neon.Muted, modifier = modifier)

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.panel(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Neon.Cyan)
        Text(label, color = Neon.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.panel().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Neon.Violet)
        Text(label, fontSize = 12.sp)
    }
}
