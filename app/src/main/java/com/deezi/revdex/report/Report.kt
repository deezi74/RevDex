package com.deezi.revdex.report

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.deezi.revdex.core.ServiceType
import com.deezi.revdex.data.MileageEntry
import com.deezi.revdex.data.ServiceRecord
import com.deezi.revdex.data.Vehicle
import com.deezi.revdex.data.VehicleStatus
import com.deezi.revdex.ui.Fmt
import java.io.File
import com.deezi.revdex.data.title
import com.deezi.revdex.data.subtitle

/**
 * A vehicle history report in the spirit of a Carfax, built only from what you logged in the app:
 * specs, odometer readings, every service with cost, and what's coming due. Shared as a PDF.
 */
object Report {
    private const val W = 612 // US Letter, points
    private const val H = 792
    private const val M = 48f

    fun build(context: Context, v: Vehicle, status: VehicleStatus, services: List<ServiceRecord>, mileage: List<MileageEntry>): File {
        val doc = PdfDocument()
        var pageNo = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNo).create())
        var canvas = page.canvas
        var y = M

        val title = Paint().apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val h2 = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; color = 0xFF5B3FD9.toInt() }
        val body = Paint().apply { textSize = 10.5f; isAntiAlias = true }
        val muted = Paint().apply { textSize = 9f; isAntiAlias = true; color = 0xFF666666.toInt() }

        fun newPageIfNeeded(need: Float) {
            if (y + need < H - M) return
            doc.finishPage(page)
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNo).create())
            canvas = page.canvas
            y = M
        }
        fun line(text: String, p: Paint = body, gap: Float = 15f) {
            newPageIfNeeded(gap)
            canvas.drawText(text.take(110), M, y, p)
            y += gap
        }
        fun row(label: String, value: String?) {
            if (value.isNullOrBlank()) return
            newPageIfNeeded(15f)
            canvas.drawText(label, M, y, muted)
            canvas.drawText(value.take(80), M + 130, y, body)
            y += 15f
        }

        line("RevDex vehicle history report", title, 26f)
        line(v.title + (v.subtitle.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), h2, 18f)
        line("Generated ${Fmt.date(System.currentTimeMillis())}. Built from records the owner logged in RevDex; not a third-party title or accident check.", muted, 22f)

        line("Vehicle", h2, 18f)
        row("VIN", v.vin)
        row("Year / make / model", listOfNotNull(v.year?.toString(), v.make, v.model).joinToString(" "))
        row("Trim", v.trim); row("Body", v.bodyClass); row("Engine", v.engine); row("Fuel", v.fuel)
        row("Drive", v.drive); row("Transmission", v.transmission); row("Color", v.color)
        row("Purchased", v.purchaseDate?.let { Fmt.date(it) + (v.purchaseMiles?.let { m -> " at ${Fmt.miles(m)}" } ?: "") })
        row("Odometer", status.currentMiles?.let { Fmt.miles(it) + if (status.estimated) " (estimated)" else "" })
        row("Average use", status.milesPerDay?.let { "${Fmt.num((it * 365).toInt())} mi / year" })
        y += 8f

        line("Upcoming maintenance", h2, 18f)
        if (status.reminders.isEmpty()) line("No reminders set.", muted)
        status.reminders.forEach { (r, d) -> row(r.title, "${d.status.name.lowercase()} · ${Fmt.due(d)}") }
        y += 8f

        val total = services.sumOf { it.cost ?: 0.0 }
        line("Service history (${services.size} records, ${Fmt.money(total)} total)", h2, 18f)
        if (services.isEmpty()) line("No services logged yet.", muted)
        services.sortedByDescending { it.date }.forEach { s ->
            val what = s.title?.takeIf { it.isNotBlank() } ?: ServiceType.of(s.type).label
            line("${Fmt.date(s.date)}   ${what}   ${s.miles?.let { Fmt.miles(it) } ?: ""}   ${Fmt.money(s.cost)}")
            listOfNotNull(s.shop, s.notes).joinToString(" · ").takeIf { it.isNotBlank() }?.let { line("      $it", muted, 13f) }
        }
        y += 8f

        line("Odometer readings", h2, 18f)
        if (mileage.isEmpty()) line("No readings logged yet.", muted)
        mileage.sortedByDescending { it.date }.forEach { m -> line("${Fmt.date(m.date)}   ${Fmt.miles(m.miles)}   ${m.note ?: ""}") }

        doc.finishPage(page)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val name = (v.title.replace(Regex("[^A-Za-z0-9]+"), "_") + "_history.pdf")
        val file = File(dir, name)
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share history report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
