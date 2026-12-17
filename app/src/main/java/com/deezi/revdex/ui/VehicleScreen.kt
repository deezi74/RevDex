package com.deezi.revdex.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.DueInfo
import com.deezi.revdex.core.DueStatus
import com.deezi.revdex.core.Nhtsa
import com.deezi.revdex.core.ServiceType
import com.deezi.revdex.data.Garage
import com.deezi.revdex.data.MileageEntry
import com.deezi.revdex.data.Reminder
import com.deezi.revdex.data.ServiceRecord
import com.deezi.revdex.data.Vehicle
import com.deezi.revdex.report.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.deezi.revdex.data.title
import com.deezi.revdex.data.subtitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleScreen(
    app: RevDexApp,
    vehicleId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddService: () -> Unit,
    onEditService: (Long) -> Unit,
) {
    val dao = app.repo.dao
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vehicle by dao.vehicle(vehicleId).collectAsState(initial = null)
    val mileage by dao.mileage(vehicleId).collectAsState(initial = emptyList())
    val services by dao.services(vehicleId).collectAsState(initial = emptyList())
    val reminders by dao.reminders(vehicleId).collectAsState(initial = emptyList())
    val garages by dao.garages().collectAsState(initial = emptyList())
    val v = vehicle
    val status = remember(v, mileage, services, reminders) { app.repo.status(v, mileage, services, reminders) }
    val owned = garages.firstOrNull { it.id == v?.garageId }?.kind == Garage.KIND_OWNED

    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var logMiles by remember { mutableStateOf(false) }
    var moveTo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editReminder by remember { mutableStateOf<Reminder?>(null) }
    var deleteReading by remember { mutableStateOf<MileageEntry?>(null) }

    Scaffold(
        containerColor = Neon.Bg,
        topBar = {
            TopAppBar(
                title = { Text(v?.title ?: "", maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit details") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Share history report (PDF)") }, onClick = {
                            menu = false
                            val car = v ?: return@DropdownMenuItem
                            scope.launch {
                                val f = withContext(Dispatchers.IO) { Report.build(context, car, status, services, mileage) }
                                Report.share(context, f)
                            }
                        })
                        DropdownMenuItem(text = { Text("Move to another garage") }, onClick = { menu = false; moveTo = true })
                        DropdownMenuItem(text = { Text("Delete car") }, onClick = { menu = false; confirmDelete = true })
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
    ) { pad ->
        if (v == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp)).background(Neon.Panel2), contentAlignment = Alignment.Center) {
                    if (v.photoPath != null) AsyncImage(File(v.photoPath), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Filled.DirectionsCar, null, tint = Neon.Muted, modifier = Modifier.size(72.dp))
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.title, style = MaterialTheme.typography.headlineMedium)
                        if (v.subtitle.isNotBlank()) Text(v.subtitle, color = Neon.Muted)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { SourceTag(v) }
                    }
                    if (owned) HealthRing(status.health)
                }
            }
            if (owned) item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f).panel()) {
                        Text("Odometer", color = Neon.Muted, fontSize = 12.sp)
                        Text(Fmt.miles(status.currentMiles), fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text(
                            when {
                                status.currentMiles == null -> "Log a reading to start"
                                status.estimated -> "estimated from your pace"
                                else -> "last reading"
                            }, color = Neon.Muted, fontSize = 11.sp,
                        )
                    }
                    Column(Modifier.weight(1f).panel()) {
                        Text("Pace", color = Neon.Muted, fontSize = 12.sp)
                        Text(status.milesPerDay?.let { "${Fmt.num((it * 30.4).toInt())} mi/mo" } ?: "—", fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text("from your readings", color = Neon.Muted, fontSize = 11.sp)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { logMiles = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Neon.Cyan)) {
                        Icon(Icons.Filled.Speed, null); Spacer(Modifier.width(6.dp)); Text("Log miles")
                    }
                    Button(onClick = onAddService, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Neon.Violet)) {
                        Icon(Icons.Filled.Build, null); Spacer(Modifier.width(6.dp)); Text("Log service")
                    }
                }
            }
            item {
                TabRow(selectedTabIndex = tab, containerColor = Neon.Bg) {
                    listOf("Upkeep", "History", "Specs", "Recalls").forEachIndexed { i, t ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                    }
                }
            }
            when (tab) {
                0 -> {
                    if (reminders.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().panel()) {
                            Text("No maintenance reminders on this car.")
                            Text("Add the standard set (oil, tires, filters, brakes, fluids, inspection) and adjust any interval.", color = Neon.Muted, fontSize = 13.sp)
                            TextButton(onClick = { scope.launch { app.repo.addDefaultReminders(v.id) } }) { Text("Add standard reminders") }
                        }
                    }
                    val byId = status.reminders.associate { it.first.id to it.second }
                    items(reminders.sortedBy { r -> when (byId[r.id]?.status) { DueStatus.OVERDUE -> 0; DueStatus.SOON -> 1; DueStatus.OK -> 2; else -> 3 } }, key = { it.id }) { r ->
                        ReminderRow(r, byId[r.id]) { editReminder = r }
                    }
                    if (reminders.isNotEmpty()) item {
                        Text("Intervals are general guidelines. Check your owner's manual and tap any item to change it.", color = Neon.Muted, fontSize = 11.sp)
                    }
                }
                1 -> {
                    val total = services.sumOf { it.cost ?: 0.0 }
                    item { Text("${services.size} services · ${Fmt.money(total)} spent · ${mileage.size} odometer readings", color = Neon.Muted, fontSize = 13.sp) }
                    val timeline: List<Any> = (services + mileage).sortedByDescending { if (it is ServiceRecord) it.date else (it as MileageEntry).date }
                    if (timeline.isEmpty()) item { Text("Nothing logged yet. Log a service or a mileage reading to build this car's history.", color = Neon.Muted) }
                    items(timeline, key = { if (it is ServiceRecord) "s${it.id}" else "m${(it as MileageEntry).id}" }) { e ->
                        when (e) {
                            is ServiceRecord -> HistoryRow(
                                title = e.title?.takeIf { it.isNotBlank() } ?: ServiceType.of(e.type).label,
                                sub = listOfNotNull(Fmt.date(e.date), e.miles?.let { Fmt.miles(it) }, e.shop).joinToString(" · "),
                                trailing = Fmt.money(e.cost), color = Neon.Violet,
                            ) { onEditService(e.id) }
                            is MileageEntry -> HistoryRow(
                                title = "Odometer ${Fmt.miles(e.miles)}", sub = listOfNotNull(Fmt.date(e.date), e.note).joinToString(" · "),
                                trailing = "", color = Neon.Cyan,
                            ) { deleteReading = e }
                        }
                    }
                }
                2 -> item { Specs(v) }
                3 -> item { Recalls(v) }
            }
        }
    }

    if (logMiles && v != null) MileageDialog(status.currentMiles, onDismiss = { logMiles = false }) { miles, date ->
        scope.launch { dao.insert(MileageEntry(vehicleId = v.id, date = date, miles = miles)) }
        logMiles = false
    }
    editReminder?.let { r -> ReminderDialog(r, status.currentMiles, onDismiss = { editReminder = null },
        onSave = { scope.launch { dao.update(it) }; editReminder = null },
        onDelete = { scope.launch { dao.delete(r) }; editReminder = null },
        onDoneToday = { miles ->
            scope.launch { app.repo.saveService(ServiceRecord(vehicleId = r.vehicleId, type = r.type, title = if (ServiceType.of(r.type) == ServiceType.OTHER) r.title else null, date = todayNoon(), miles = miles)) }
            editReminder = null
        },
    ) }
    deleteReading?.let { e ->
        AlertDialog(
            onDismissRequest = { deleteReading = null },
            title = { Text("Delete this reading?") },
            text = { Text("${Fmt.miles(e.miles)} on ${Fmt.date(e.date)}") },
            confirmButton = { TextButton(onClick = {
                scope.launch { dao.delete(e) }; deleteReading = null
                Toast.makeText(context, "Reading deleted", Toast.LENGTH_SHORT).show()
            }) { Text("Delete", color = Neon.Red) } },
            dismissButton = { TextButton(onClick = { deleteReading = null }) { Text("Cancel") } },
        )
    }
    if (moveTo && v != null) {
        var target by remember { mutableStateOf(v.garageId) }
        AlertDialog(
            onDismissRequest = { moveTo = false },
            title = { Text("Move to garage") },
            text = { GarageDropdown(garages.map { it.id to it.name }, target) { target = it } },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        dao.update(v.copy(garageId = target))
                        if (garages.firstOrNull { it.id == target }?.kind == Garage.KIND_OWNED) app.repo.addDefaultReminders(v.id)
                    }
                    moveTo = false
                }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = { moveTo = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete && v != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${v.title}?") },
        text = { Text("Its photo, service history, mileage and reminders are deleted too. This can't be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; scope.launch { app.repo.deleteVehicle(v); onBack() } }) { Text("Delete", color = Neon.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun HealthRing(score: Int) {
    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            drawArc(Neon.Panel2, 135f, 270f, false, topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(Brush.sweepGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Cyan)), 135f, 270f * score / 100f, false,
                topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", fontWeight = FontWeight.Black, fontSize = 22.sp, color = healthColor(score))
            Text("health", fontSize = 10.sp, color = Neon.Muted)
        }
    }
}

@Composable
private fun ReminderRow(r: Reminder, due: DueInfo?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Neon.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val c = if (!r.enabled) Neon.Muted else due?.let { statusColor(it.status) } ?: Neon.Muted
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, fontWeight = FontWeight.SemiBold)
            Text(
                if (!r.enabled) "Off" else due?.let { Fmt.due(it) } ?: "",
                color = c, fontSize = 13.sp,
            )
        }
        Text(
            listOfNotNull(r.intervalMiles?.let { "${Fmt.num(it)} mi" }, r.intervalMonths?.let { "$it mo" }).joinToString(" / "),
            color = Neon.Muted, fontSize = 12.sp,
        )
    }
}

@Composable
private fun HistoryRow(title: String, sub: String, trailing: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Neon.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 36.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Neon.Muted, fontSize = 13.sp)
        }
        Text(trailing, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Specs(v: Vehicle) {
    Column(Modifier.fillMaxWidth().panel(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            "VIN" to v.vin, "Year" to v.year?.toString(), "Make" to v.make, "Model" to v.model, "Trim" to v.trim,
            "Body" to v.bodyClass, "Engine" to v.engine, "Fuel" to v.fuel, "Drive" to v.drive, "Transmission" to v.transmission,
            "Color" to v.color, "Plate" to v.plate, "Purchased" to v.purchaseDate?.let { Fmt.date(it) },
            "Miles at purchase" to v.purchaseMiles?.let { Fmt.miles(it) }, "Notes" to v.notes,
        ).filter { !it.second.isNullOrBlank() }.forEach { (k, value) ->
            Row {
                Text(k, color = Neon.Muted, modifier = Modifier.width(120.dp), fontSize = 13.sp)
                Text(value ?: "", fontSize = 14.sp)
            }
        }
        if (v.vin == null) Text("Add the VIN (Edit details) to fill in engine, trim and more from NHTSA.", color = Neon.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Recalls(v: Vehicle) {
    val context = LocalContext.current
    if (v.make == null || v.model == null || v.year == null) {
        Text("Recalls need the year, make and model. Add the VIN or fill them in under Edit details.", color = Neon.Muted)
        return
    }
    val result by produceState<Result<List<Nhtsa.Recall>>?>(null, v.make, v.model, v.year) {
        value = runCatching { withContext(Dispatchers.IO) { Nhtsa.recalls(v.make, v.model, v.year) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (val r = result) {
            null -> Text("Checking NHTSA recalls…", color = Neon.Muted)
            else -> r.fold(
                onSuccess = { list ->
                    Text(
                        if (list.isEmpty()) "No recalls on record for the ${v.year} ${v.make} ${v.model}."
                        else "${list.size} recall(s) for the ${v.year} ${v.make} ${v.model}. These cover the model, not necessarily your car.",
                        color = if (list.isEmpty()) Neon.Green else Neon.Amber,
                    )
                    list.forEach { rc ->
                        Column(Modifier.fillMaxWidth().panel()) {
                            Text(rc.component, fontWeight = FontWeight.Bold)
                            Text("Campaign ${rc.campaign} · ${rc.reportDate}", color = Neon.Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(rc.summary, fontSize = 13.sp)
                            if (rc.remedy.isNotBlank()) Text("Fix: ${rc.remedy}", fontSize = 13.sp, color = Neon.Cyan, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                },
                onFailure = { Text("Couldn't reach NHTSA. Check your connection and open this tab again.", color = Neon.Red) },
            )
        }
        if (v.vin != null) OutlinedButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.nhtsa.gov/recalls?vin=${v.vin}")))
        }) { Text("Check open recalls for this exact VIN on nhtsa.gov") }
    }
}

@Composable
fun MileageDialog(current: Int?, onDismiss: () -> Unit, onSave: (Int, Long) -> Unit) {
    var miles by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayNoon()) }
    val m = Fmt.parseMiles(miles)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log odometer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField("Miles on the odometer", miles) { miles = it }
                current?.let { Text("Last known: ${Fmt.miles(it)}", color = Neon.Muted, fontSize = 12.sp) }
                DateField("Date", date) { date = it }
            }
        },
        confirmButton = { TextButton(enabled = m != null, onClick = { onSave(m!!, date) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReminderDialog(r: Reminder, currentMiles: Int?, onDismiss: () -> Unit, onSave: (Reminder) -> Unit, onDelete: () -> Unit, onDoneToday: (Int?) -> Unit) {
    var title by remember { mutableStateOf(r.title) }
    var everyMiles by remember { mutableStateOf(r.intervalMiles?.toString() ?: "") }
    var everyMonths by remember { mutableStateOf(r.intervalMonths?.toString() ?: "") }
    var lastMiles by remember { mutableStateOf(r.lastDoneMiles?.toString() ?: "") }
    var lastDate by remember { mutableStateOf(r.lastDoneDate) }
    var enabled by remember { mutableStateOf(r.enabled) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Name", title) { title = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Every … miles", everyMiles, Modifier.weight(1f)) { everyMiles = it }
                    NumberField("or … months", everyMonths, Modifier.weight(1f)) { everyMonths = it }
                }
                Text("Last done", color = Neon.Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("At miles", lastMiles, Modifier.weight(1f)) { lastMiles = it }
                    DateField("On", lastDate, Modifier.weight(1f)) { lastDate = it }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Notify me", Modifier.weight(1f)); Switch(enabled, { enabled = it })
                }
                TextButton(onClick = { onDoneToday(currentMiles) }) { Text("I did this today" + (currentMiles?.let { " (${Fmt.miles(it)})" } ?: "")) }
                TextButton(onClick = onDelete) { Text("Remove this reminder", color = Neon.Red) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(r.copy(
                    title = title.ifBlank { r.title },
                    intervalMiles = Fmt.parseMiles(everyMiles), intervalMonths = everyMonths.filter { it.isDigit() }.toIntOrNull(),
                    lastDoneMiles = Fmt.parseMiles(lastMiles), lastDoneDate = lastDate, enabled = enabled, lastNotifiedAt = null,
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
