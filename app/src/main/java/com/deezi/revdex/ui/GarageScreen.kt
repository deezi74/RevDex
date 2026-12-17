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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.data.Vehicle
import kotlinx.coroutines.launch
import java.io.File
import com.deezi.revdex.data.title
import com.deezi.revdex.data.subtitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    app: RevDexApp,
    garageId: Long,
    onBack: () -> Unit,
    onVehicle: (Long) -> Unit,
    onScan: () -> Unit,
    onScanVin: () -> Unit,
    onAdd: () -> Unit,
) {
    val dao = app.repo.dao
    val scope = rememberCoroutineScope()
    val garage by dao.garage(garageId).collectAsState(initial = null)
    val vehicles by dao.vehicles(garageId).collectAsState(initial = emptyList())
    var menu by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Neon.Bg,
        topBar = {
            TopAppBar(
                title = { Text(garage?.name ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Rename / change type") }, onClick = { menu = false; rename = true })
                        DropdownMenuItem(text = { Text("Delete garage") }, onClick = { menu = false; confirmDelete = true })
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
        floatingActionButton = {
            Box {
                ExtendedFloatingActionButton(onClick = { addMenu = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add car") })
                DropdownMenu(addMenu, { addMenu = false }) {
                    DropdownMenuItem(text = { Text("Scan with camera") }, leadingIcon = { Icon(Icons.Filled.CameraAlt, null) }, onClick = { addMenu = false; onScan() })
                    DropdownMenuItem(text = { Text("Scan or type the VIN") }, leadingIcon = { Icon(Icons.Filled.QrCodeScanner, null) }, onClick = { addMenu = false; onScanVin() })
                    DropdownMenuItem(text = { Text("Enter by hand") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { addMenu = false; onAdd() })
                }
            }
        },
    ) { pad ->
        if (vehicles.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(pad).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.DirectionsCar, null, tint = Neon.Muted, modifier = Modifier.size(64.dp))
                Text("No cars here yet", style = MaterialTheme.typography.titleMedium)
                Text(garage?.let { kindLabel(it.kind) } ?: "", color = Neon.Muted)
            }
        } else LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(vehicles, key = { it.id }) { v -> VehicleCard(v) { onVehicle(v.id) } }
        }
    }

    if (rename) garage?.let { g ->
        GarageDialog("Edit garage", g.name, g.kind, onDismiss = { rename = false }) { name, kind ->
            scope.launch { dao.update(g.copy(name = name, kind = kind)) }; rename = false
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${garage?.name}?") },
        text = { Text("This also deletes the ${vehicles.size} car(s) in it and their service history. It can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch { vehicles.forEach { app.repo.deleteVehicle(it) }; garage?.let { dao.delete(it) }; onBack() }
            }) { Text("Delete", color = Neon.Red) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
fun VehicleCard(v: Vehicle, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Neon.Panel).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).background(Neon.Panel2), contentAlignment = Alignment.Center) {
            if (v.photoPath != null) AsyncImage(File(v.photoPath), null, contentScale = ContentScale.Crop, modifier = Modifier.size(84.dp))
            else Icon(Icons.Filled.DirectionsCar, null, tint = Neon.Muted, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(v.title, style = MaterialTheme.typography.titleMedium)
            if (v.subtitle.isNotBlank()) Text(v.subtitle, color = Neon.Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                SourceTag(v)
                v.vin?.let { Tag("VIN", Neon.Cyan) }
            }
        }
    }
}

@Composable
fun SourceTag(v: Vehicle) = when (v.source) {
    "SCAN_BADGE" -> Tag("Badge scan ${Fmt.pct(v.confidence)}", Neon.Violet)
    "SCAN_AI" -> Tag("AI scan ${Fmt.pct(v.confidence)}", Neon.Pink)
    "VIN" -> Tag("VIN decoded", Neon.Green)
    "SCAN_TYPE" -> Tag("Type scan ${Fmt.pct(v.confidence)}", Neon.Amber)
    else -> Tag("Added by hand", Neon.Muted)
}

@Composable
fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
