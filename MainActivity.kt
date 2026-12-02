package com.rxnyz.saveeditor

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

// ---------- Palette ----------
private val C_BG = 0xFF0A0E16.toInt()
private val C_CARD = 0xFF121926.toInt()
private val C_STROKE = 0xFF1F2A3F.toInt()
private val C_FIELD = 0xFF0C111B.toInt()
private val C_FIELD_STROKE = 0xFF26324A.toInt()
private val C_TEXT = 0xFFF1F4FA.toInt()
private val C_MUTED = 0xFF8D99B0.toInt()
private val C_MUTED_DIM = 0xFF55617A.toInt()
private val C_ACCENT = 0xFFFFC94A.toInt()
private val C_ACCENT_DIM = 0xFF3A3017.toInt()
private val C_ON_ACCENT = 0xFF1A1405.toInt()
private val C_OK = 0xFF3DDC97.toInt()
private val C_OK_DIM = 0xFF123226.toInt()
private val C_ON_OK = 0xFF06210F.toInt()
private val C_ERR = 0xFFFF7A7A.toInt()
private val C_ERR_DIM = 0xFF3A1A1F.toInt()
private val C_WARN_DIM = 0xFF2A2312.toInt()
private val C_BLUE = 0xFF6EA8FF.toInt()

class MainActivity : ComponentActivity() {
    private var rootJson: JSONObject? = null
    private var finance: JSONObject? = null
    private var world: JSONObject? = null
    private var club: JSONObject? = null
    private var ledger: JSONArray? = null
    private var teamId = ""
    private var compId = ""
    private var teamName = "Unknown club"
    private var loadedName = "No save loaded"
    private val fields = linkedMapOf<String, EditText>()
    private lateinit var status: TextView
    private lateinit var clubHeader: TextView
    private lateinit var clubMeta: TextView
    private lateinit var container: LinearLayout
    private lateinit var currentCard: LinearLayout

    private val openSave = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadSave(uri)
    }
    private val exportSave = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) writeSave(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    // ---------- UI helpers ----------
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun shape(fill: Int, radiusDp: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }

    private fun lp(
        top: Int = 0,
        bottom: Int = 0,
        width: Int = ViewGroup.LayoutParams.MATCH_PARENT
    ): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(top), 0, dp(bottom))
        }

    private fun tv(text: String, size: Float, color: Int, family: String? = null): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (family != null) typeface = Typeface.create(family, Typeface.NORMAL)
        }

    private fun chip(text: String, bg: Int, fg: Int): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.06f
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = shape(bg, 12)
        }

    private fun newCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = shape(C_CARD, 20, C_STROKE, 1)
        }
        container.addView(card, lp(bottom = 14))
        return card
    }

    private fun button(text: String, fill: Int, fg: Int, strokeColor: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            setAllCaps(false)
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(fg)
            stateListAnimator = null
            minimumHeight = dp(54)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            val base = shape(fill, 16, strokeColor, if (strokeColor != 0) 1 else 0)
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)
            setOnClickListener { action() }
        }

    private fun setStatus(msg: String, kind: Int) {
        // kind: 0 = neutral, 1 = ok, 2 = error
        val bg: Int
        val fg: Int
        when (kind) {
            1 -> { bg = C_OK_DIM; fg = C_OK }
            2 -> { bg = C_ERR_DIM; fg = C_ERR }
            else -> { bg = C_FIELD; fg = C_MUTED }
        }
        status.text = msg
        status.setTextColor(fg)
        status.background = shape(bg, 12)
    }

    // ---------- Screen ----------
    private fun buildUi() {
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG

        val scroll = ScrollView(this).apply {
            setBackgroundColor(C_BG)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        scroll.addView(container)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF24345F.toInt(), 0xFF111827.toInt())
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), C_STROKE)
            }
        }
        container.addView(header, lp(bottom = 14))
        header.addView(
            chip("V1  •  OFFLINE", C_ACCENT_DIM, C_ACCENT),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        header.addView(tv("RXNYZ SAVE EDITOR", 26f, C_TEXT, "sans-serif-black"), lp(top = 14))
        header.addView(tv("eFootball Liga Utama 73 • Offline save editor", 13f, C_MUTED), lp(top = 4, bottom = 18))
        header.addView(
            button("📂  Import Save (.imlsave)", C_ACCENT, C_ON_ACCENT, 0) { openSave.launch(arrayOf("*/*")) },
            lp()
        )

        // Club / status card
        val clubCard = newCard()
        clubHeader = tv("Belum ada save dibuka", 21f, C_TEXT, "sans-serif-medium")
        clubMeta = tv("Import file save untuk mulai mengedit.", 13f, C_MUTED)
        status = chip("Menunggu file save", C_FIELD, C_MUTED)
        clubCard.addView(clubHeader, lp())
        clubCard.addView(clubMeta, lp(top = 4))
        clubCard.addView(status, lp(top = 14, width = ViewGroup.LayoutParams.WRAP_CONTENT))

        addSection("💰  CLUB FINANCE", C_ACCENT)
        addField("Total transfer budget (€M)", "club_budget")
        addField("Weekly wage cap (€K)", "wage_cap")
        addField("Payroll mingguan (€K)", "payroll")
        addField("Dana dialokasikan ke gaji (€K)", "wage_alloc")

        addSection("📈  PENDAPATAN TERCATAT (€M)", C_OK)
        addField("TV revenue", "rev_tv")
        addField("Matchday tickets (total)", "rev_matchday")
        addField("Sponsorship", "rev_sponsor")
        addField("European competition bonus", "rev_europe")

        addSection("🏢  OPERASIONAL", C_BLUE)
        addField("Biaya operasional bulanan (€M)", "ops")

        // Actions
        container.addView(
            button("👁  Preview Perubahan", C_CARD, C_TEXT, C_FIELD_STROKE) { preview() },
            lp(top = 4, bottom = 10)
        )
        container.addView(
            button("💾  Export Save Baru (.imlsave)", C_OK, C_ON_OK, 0) { exportSave.launch(exportName()) },
            lp(bottom = 16)
        )

        // Notes
        val note = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = shape(C_WARN_DIM, 16, C_ACCENT_DIM, 1)
        }
        note.addView(
            tv(
                "⚠️  V1 mengedit nilai keuangan yang tersimpan di save. Beberapa pemasukan masa depan mungkin dihitung ulang oleh game.",
                12f, C_ACCENT
            ),
            lp()
        )
        note.addView(
            tv("Selalu simpan sebagai file baru. Jangan hapus backup save asli.", 12f, C_MUTED),
            lp(top = 8)
        )
        container.addView(note, lp(bottom = 18))

        val footer = tv("RXNYZ Save Editor • v1.0", 11f, C_MUTED_DIM)
        footer.gravity = Gravity.CENTER
        container.addView(footer, lp())

        setEditorEnabled(false)
    }

    private fun addSection(title: String, accent: Int) {
        currentCard = newCard()
        val t = tv(title, 13f, accent, "sans-serif-medium")
        t.letterSpacing = 0.1f
        currentCard.addView(t, lp(bottom = 2))
    }

    private fun addField(caption: String, key: String) {
        currentCard.addView(tv(caption, 12f, C_MUTED, "sans-serif-medium"), lp(top = 14, bottom = 6))
        val edit = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setTextColor(C_TEXT)
            setHintTextColor(C_MUTED_DIM)
            hint = "Masukkan nilai"
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(C_FIELD, 12, C_FIELD_STROKE, 1)
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) shape(C_FIELD, 12, C_ACCENT, 2)
                else shape(C_FIELD, 12, C_FIELD_STROKE, 1)
            }
        }
        fields[key] = edit
        currentCard.addView(edit, lp())
    }

    private fun setEditorEnabled(enabled: Boolean) {
        fields.values.forEach {
            it.isEnabled = enabled
            it.alpha = if (enabled) 1f else 0.45f
        }
    }

    // ---------- Logic ----------
    private fun loadSave(uri: Uri) {
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("File tidak dapat dibaca")
            val decoded = if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            } else bytes
            val parsed = JSONObject(decoded.toString(Charsets.UTF_8))
            require(parsed.optString("format") == "73ml-save") { "Format bukan 73ml-save yang dikenali V1." }
            val meta = parsed.getJSONObject("meta")
            val summary = parsed.getJSONObject("summary")
            teamId = summary.opt("team").toString()
            compId = summary.opt("comp").toString()
            val financeText = meta.optString("iml_finance_v1")
            val worldText = meta.optString("iml_world_lg_$compId")
            require(financeText.isNotBlank() && worldText.isNotBlank()) { "Data finance/world league tidak ditemukan." }
            val f = JSONObject(financeText)
            val w = JSONObject(worldText)
            val clubs = w.getJSONObject("clubs")
            val c = clubs.getJSONObject(teamId)
            rootJson = parsed
            finance = f
            world = w
            club = c
            ledger = f.optJSONArray("ledger") ?: JSONArray()
            teamName = c.optString("name", summary.optString("team_name", "Unknown club"))
            loadedName = uri.lastPathSegment ?: "save.imlsave"

            put("club_budget", f.optDouble("budget", c.optDouble("budget", 0.0)))
            put("wage_cap", c.optDouble("wage_cap", 0.0))
            put("payroll", c.optDouble("payroll", 0.0))
            put("wage_alloc", f.optDouble("wage_alloc", 0.0))
            put("ops", f.optDouble("ops", 0.0))
            put("rev_tv", sumLedger("tv"))
            put("rev_matchday", sumLedger("matchday"))
            put("rev_sponsor", sumLedger("sponsor"))
            put("rev_europe", sumLedger("europe"))
            clubHeader.text = teamName
            clubMeta.text = "Musim ${summary.optInt("season")} • Matchday ${summary.optInt("round")}"
            setStatus("Save terbaca • Klub ID $teamId • Kompetisi $compId • ${decoded.size / 1024} KB", 1)
            setEditorEnabled(true)
            Toast.makeText(this, "Save berhasil diimport", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            setEditorEnabled(false)
            setStatus("Gagal membaca save: ${e.message}", 2)
            Toast.makeText(this, "File tidak dikenali atau rusak", Toast.LENGTH_LONG).show()
        }
    }

    private fun sumLedger(kind: String): Double {
        var total = 0.0
        val arr = ledger ?: return 0.0
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            if (row.optString("kind") == kind) total += row.optDouble("amount", 0.0)
        }
        return total
    }

    private fun put(key: String, value: Double) {
        fields[key]?.setText(String.format(java.util.Locale.US, "%.3f", value).trimEnd('0').trimEnd('.'))
    }

    private fun read(key: String): Double {
        val raw = fields[key]?.text?.toString()?.trim().orEmpty()
        return raw.toDoubleOrNull() ?: throw IllegalArgumentException("Nilai tidak valid: $key")
    }

    private fun preview() {
        try {
            val lines = listOf(
                "Transfer budget klub: €${read("club_budget")}M",
                "Weekly wage cap: €${read("wage_cap")}K",
                "Payroll: €${read("payroll")}K",
                "Wage allocation: €${read("wage_alloc")}K",
                "TV: €${read("rev_tv")}M",
                "Matchday: €${read("rev_matchday")}M",
                "Sponsor: €${read("rev_sponsor")}M",
                "European bonus: €${read("rev_europe")}M",
                "Operasional: €${read("ops")}M"
            )
            android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Preview nilai yang akan disimpan")
                .setMessage(lines.joinToString("\n"))
                .setPositiveButton("OK", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun exportName(): String {
        val safe = teamName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "RXNYZ_${safe}_edited.imlsave"
    }

    private fun writeSave(uri: Uri) {
        try {
            val parsed = rootJson ?: error("Import save terlebih dahulu")
            val f = finance ?: error("Finance tidak tersedia")
            val w = world ?: error("World data tidak tersedia")
            val c = club ?: error("Data klub tidak tersedia")
            val arr = ledger ?: JSONArray()

            val budget = read("club_budget")
            val cap = read("wage_cap")
            val payrollValue = read("payroll")
            val allocation = read("wage_alloc")
            require(budget >= 0 && cap >= 0 && payrollValue >= 0 && allocation >= 0) {
                "Nilai keuangan tidak boleh negatif."
            }

            c.put("budget", budget)
            f.put("budget", budget)
            c.put("wage_cap", cap)
            c.put("payroll", payrollValue)
            f.put("wage_alloc", allocation)
            f.put("ops", read("ops"))

            setLedgerTotal(arr, "tv", read("rev_tv"))
            setLedgerTotal(arr, "matchday", read("rev_matchday"))
            setLedgerTotal(arr, "sponsor", read("rev_sponsor"))
            setLedgerTotal(arr, "europe", read("rev_europe"))

            val meta = parsed.getJSONObject("meta")
            meta.put("iml_finance_v1", f.toString())
            meta.put("iml_world_lg_$compId", w.toString())

            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { gz ->
                gz.write(parsed.toString().toByteArray(Charsets.UTF_8))
            }
            contentResolver.openOutputStream(uri, "w")?.use { it.write(out.toByteArray()) }
                ?: error("Tidak dapat menulis file tujuan")
            setStatus("Export selesai • ${uri.lastPathSegment}", 1)
            Toast.makeText(this, "Save baru berhasil diekspor", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            setStatus("Export gagal: ${e.message}", 2)
            Toast.makeText(this, "Export gagal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // Preserve ledger rows and their metadata; store the chosen total in the first
    // matching row and zero the other rows. This edits recorded entries only.
    private fun setLedgerTotal(arr: JSONArray, kind: String, total: Double) {
        var first = -1
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            if (row.optString("kind") == kind) {
                if (first < 0) first = i
                row.put("amount", 0.0)
            }
        }
        if (first >= 0) arr.getJSONObject(first).put("amount", total)
        else if (total != 0.0) {
            arr.put(JSONObject().put("season", 1).put("fixture", 0)
                .put("kind", kind).put("amount", total).put("note", "Edited with RXNYZ Save Editor"))
        }
    }
}
