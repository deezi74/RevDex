package com.deezi.revdex.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deezi.revdex.Images
import com.deezi.revdex.Prefill
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.Nhtsa
import com.deezi.revdex.core.ServiceType
import com.deezi.revdex.core.Vin
import com.deezi.revdex.data.Garage
import com.deezi.revdex.data.MileageEntry
import com.deezi.revdex.data.ServiceRecord
import com.deezi.revdex.data.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleEditScreen(app: RevDexApp, vehicleId: Long?, garageId: Long?, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val dao = app.repo.dao
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val garages by dao.garages().collectAsState(initial = emptyList())

    var loaded by remember { mutableStateOf(false) }
    var base by remember { mutableStateOf<Vehicle?>(null) }
    var gid by remember { mutableStateOf(garageId) }
    var nickname by remember { mutableStateOf("") }
    var vin by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var trim by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var engine by remember { mutableStateOf("") }
    var fuel by remember { mutableStateOf("") }
    var drive by remember { mutableStateOf("") }
    var trans by remember { mutableStateOf("") }
    var purchaseDate by remember { mutableStateOf<Long?>(null) }
    var purchaseMiles by remember { mutableStateOf("") }
    var odometer by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf<String?>(null) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var decodeMsg by remember { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf("MANUAL") }
    var confidence by remember { mutableStateOf<Double?>(null) }

    fun fill(v: Vehicle) {
        nickname = v.nickname ?: ""; vin = v.vin ?: ""; year = v.year?.toString() ?: ""; make = v.make ?: ""
        model = v.model ?: ""; trim = v.trim ?: ""; color = v.color ?: ""; plate = v.plate ?: ""; body = v.bodyClass ?: ""
        engine = v.engine ?: ""; fuel = v.fuel ?: ""; drive = v.drive ?: ""; trans = v.transmission ?: ""
        purchaseDate = v.purchaseDate; purchaseMiles = v.purchaseMiles?.toString() ?: ""; notes = v.notes ?: ""
        photoPath = v.photoPath; source = v.source; confidence = v.confidence
        if (v.garageId != 0L) gid = v.garageId
    }

    LaunchedEffect(vehicleId) {
        if (loaded) return@LaunchedEffect
        if (vehicleId != null) dao.vehicleNow(vehicleId)?.let { base = it; fill(it) }
        else {
            val (draft, photo, miles) = Prefill.take()
            draft?.let { fill(it) }
            photoBitmap = photo
            odometer = miles?.toString() ?: ""
        }
        loaded = true
    }
    LaunchedEffect(garages) {
        if (gid == null && garages.isNotEmpty()) gid = (garages.firstOrNull { it.kind == Garage.KIND_OWNED } ?: garages.first()).id
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) { Images.importUri(context, uri, app.repo.photoDir()) }?.let { photoPath = it; photoBitmap = null }
        }
    }

    fun decode() {
        val clean = Vin.normalize(vin)
        vin = clean
        decodeMsg = "Decoding…"
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { Nhtsa.decodeVin(clean) } }
            val d = r.getOrNull()
            if (d != null && d.ok) {
                d.year?.let { year = it.toString() }; d.make?.let { make = it }; d.model?.let { model = it }
                d.trim?.let { trim = it }; d.bodyClass?.let { body = it }; d.engine?.let { engine = it }
                d.fuel?.let { fuel = it }; d.drive?.let { drive = it }; d.transmission?.let { trans = it }
                source = "VIN"; confidence = null
                decodeMsg = "Filled in from NHTSA: ${d.summary}"
            } else decodeMsg = if (r.isFailure) "Couldn't reach NHTSA." else "NHTSA has no match for this VIN."
        }
    }

    Scaffold(
        containerColor = Neon.Bg,
        topBar = {
            TopAppBar(
                title = { Text(if (vehicleId == null) "Add car" else "Edit car") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val mod = Modifier.size(96.dp).clip(RoundedCornerShape(14.dp))
                when {
                    photoBitmap != null -> Image(photoBitmap!!.asImageBitmap(), null, mod, contentScale = ContentScale.Crop)
                    photoPath != null -> AsyncImage(File(photoPath!!), null, mod, contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(if (photoPath != null || photoBitmap != null) "Change photo" else "Add photo")
                    }
                    if (photoPath != null || photoBitmap != null) TextButton(onClick = { photoPath = null; photoBitmap = null }) { Text("Remove photo") }
                }
            }
            GarageDropdown(garages.map { it.id to it.name }, gid) { gid = it }
            LabeledField("Nickname (optional)", nickname) { nickname = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LabeledField("VIN", vin, Modifier.weight(1f)) { vin = it.uppercase().take(17) }
                Spacer(Modifier.width(8.dp))
                Button(enabled = Vin.normalize(vin).length == 17, onClick = { decode() }) { Text("Decode") }
            }
            val nv = Vin.normalize(vin)
            if (nv.length == 17 && !Vin.isValid(nv)) Text("The check digit doesn't match. Re-check the VIN (fine for some non-U.S. cars).", color = Neon.Amber, fontSize = 12.sp)
            decodeMsg?.let { Text(it, color = Neon.Muted, fontSize = 12.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Year", year, Modifier.weight(1f)) { year = it.filter { c -> c.isDigit() }.take(4) }
                LabeledField("Make", make, Modifier.weight(2f)) { make = it }
            }
            LabeledField("Model", model) { model = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Trim", trim, Modifier.weight(1f)) { trim = it }
                LabeledField("Color", color, Modifier.weight(1f)) { color = it }
            }
            LabeledField("License plate", plate) { plate = it }
            SectionTitle("Specs")
            LabeledField("Body style", body) { body = it }
            LabeledField("Engine", engine) { engine = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Fuel", fuel, Modifier.weight(1f)) { fuel = it }
                LabeledField("Drive", drive, Modifier.weight(1f)) { drive = it }
            }
            LabeledField("Transmission", trans) { trans = it }
            SectionTitle("Ownership")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField("Purchase date", purchaseDate, Modifier.weight(1f)) { purchaseDate = it }
                NumberField("Miles at purchase", purchaseMiles, Modifier.weight(1f)) { purchaseMiles = it }
            }
            NumberField(if (vehicleId == null) "Current odometer" else "New odometer reading (optional)", odometer) { odometer = it }
            LabeledField("Notes", notes, singleLine = false) { notes = it }
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = gid != null && (make.isNotBlank() || model.isNotBlank() || nickname.isNotBlank() || vin.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Neon.Cyan),
                onClick = {
                    scope.launch {
                        val path = photoBitmap?.let { withContext(Dispatchers.IO) { Images.save(app.repo.photoDir(), it) } } ?: photoPath
                        base?.photoPath?.takeIf { it != path }?.let { File(it).delete() }
                        val v = (base ?: Vehicle(garageId = gid!!)).copy(
                            garageId = gid!!, nickname = nickname.ifBlank { null }, vin = Vin.normalize(vin).ifBlank { null },
                            year = year.toIntOrNull(), make = make.trim().ifBlank { null }, model = model.trim().ifBlank { null },
                            trim = trim.ifBlank { null }, color = color.ifBlank { null }, plate = plate.ifBlank { null },
                            bodyClass = body.ifBlank { null }, engine = engine.ifBlank { null }, fuel = fuel.ifBlank { null },
                            drive = drive.ifBlank { null }, transmission = trans.ifBlank { null }, purchaseDate = purchaseDate,
                            purchaseMiles = Fmt.parseMiles(purchaseMiles), notes = notes.ifBlank { null }, photoPath = path,
                            source = source, confidence = confidence,
                        )
                        val id = if (base == null) dao.insert(v) else { dao.update(v); v.id }
                        Fmt.parseMiles(odometer)?.let { dao.insert(MileageEntry(vehicleId = id, date = System.currentTimeMillis(), miles = it)) }
                        if (garages.firstOrNull { it.id == gid }?.kind == Garage.KIND_OWNED && base == null) app.repo.addDefaultReminders(id)
                        onSaved(id)
                    }
                },
            ) { Text("Save") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceEditScreen(app: RevDexApp, vehicleId: Long, serviceId: Long?, onBack: () -> Unit) {
    val dao = app.repo.dao
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf<ServiceRecord?>(null) }
    var type by remember { mutableStateOf(ServiceType.OIL_CHANGE) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayNoon()) }
    var miles by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    LaunchedEffect(serviceId) {
        serviceId?.let { dao.service(it) }?.let { s ->
            base = s; type = ServiceType.of(s.type); title = s.title ?: ""; date = s.date
            miles = s.miles?.toString() ?: ""; cost = s.cost?.let { "%.2f".format(it) } ?: ""; shop = s.shop ?: ""; notes = s.notes ?: ""
        }
    }

    Scaffold(
        containerColor = Neon.Bg,
        topBar = {
            TopAppBar(
                title = { Text(if (serviceId == null) "Log service" else "Edit service") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Dropdown("What was done", ServiceType.entries.map { it to it.label }, type, Modifier.fillMaxWidth()) { type = it }
            if (type == ServiceType.OTHER || type == ServiceType.REPAIR) LabeledField("Description", title) { title = it }
            DateField("Date", date) { date = it }
            NumberField("Odometer (miles)", miles) { miles = it }
            NumberField("Cost ($)", cost, decimal = true) { cost = it }
            LabeledField("Shop / who did it", shop) { shop = it }
            LabeledField("Notes (oil type, parts, warranty…)", notes, singleLine = false) { notes = it }
            Text("Saving also resets this item's reminder and counts as an odometer reading.", color = Neon.Muted, fontSize = 12.sp)
            Button(
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Neon.Violet),
                onClick = {
                    scope.launch {
                        app.repo.saveService(
                            (base ?: ServiceRecord(vehicleId = vehicleId, type = type.name, date = date)).copy(
                                type = type.name, title = title.ifBlank { null }, date = date, miles = Fmt.parseMiles(miles),
                                cost = Fmt.parseMoney(cost), shop = shop.ifBlank { null }, notes = notes.ifBlank { null },
                            )
                        )
                        onBack()
                    }
                },
            ) { Text("Save") }
            base?.let { s -> TextButton(onClick = { scope.launch { dao.delete(s); onBack() } }) { Text("Delete this record", color = Neon.Red) } }
        }
    }
}
