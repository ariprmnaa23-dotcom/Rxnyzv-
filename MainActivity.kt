package com.rxnyz.saveeditor

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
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
private val C_PURPLE = 0xFFB794F6.toInt()

private const val APP_VERSION = "1.2"

// Largest integer a double (and JSON in JS) represents exactly.
private const val MAX_WALLET = 9007199254740991.0
private const val INT_LIMIT = 2147483647.0
private val COACH_KEYS = listOf("coach_wallet", "coach_coaching", "coach_negotiation", "coach_youth", "coach_management")

class MainActivity : ComponentActivity() {
    private var rootJson: JSONObject? = null
    private var finance: JSONObject? = null
    private var world: JSONObject? = null
    private var club: JSONObject? = null
    private var ledger: JSONArray? = null
    private var coach: JSONObject? = null
    private var teamId = ""
    private var compId = ""
    private var teamName = "Unknown club"

    // UI / app state (kept so the screen can be rebuilt when the language changes)
    private var lang = "id"
    private var hasSave = false
    private var hasCoach = false
    private var editorEnabled = false
    private var season = 0
    private var round = 0
    private var loadedKb = 0
    private var statusKey = "idle"
    private var statusArg = ""

    private val fields = linkedMapOf<String, EditText>()
    private lateinit var status: TextView
    private lateinit var clubHeader: TextView
    private lateinit var clubMeta: TextView
    private lateinit var coachHint: TextView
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
        val saved = getSharedPreferences("rxnyz", android.content.Context.MODE_PRIVATE).getString("lang", null)
        val sys = Locale.getDefault().language
        lang = saved ?: if (sys == "in" || sys == "id") "id" else "en"
        buildUi()
    }

    // ---------- Language ----------
    private fun t(id: String, en: String): String = if (lang == "en") en else id

    private fun setLang(code: String) {
        if (code == lang) return
        lang = code
        getSharedPreferences("rxnyz", android.content.Context.MODE_PRIVATE)
            .edit().putString("lang", code).apply()
        rebuildUi()
    }

    private fun rebuildUi() {
        val values = fields.mapValues { it.value.text.toString() }
        val oldScroll = container.parent as? ScrollView
        val scrollY = oldScroll?.scrollY ?: 0
        fields.clear()
        buildUi()
        values.forEach { (k, v) -> fields[k]?.setText(v) }
        val newScroll = container.parent as? ScrollView
        newScroll?.post { newScroll.scrollTo(0, scrollY) }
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

    // ---------- Logo ----------
    // Uses res/drawable/logo.* when the build provides one, otherwise draws a built-in monogram.
    private fun makeLogo(sizeDp: Int): View {
        val params = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
            setMargins(0, 0, dp(14), 0)
        }
        val resId = resources.getIdentifier("logo", "drawable", packageName)
        if (resId != 0) {
            return ImageView(this).apply {
                setImageResource(resId)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(C_FIELD, 16)
                clipToOutline = true
                outlineProvider = ViewOutlineProvider.BACKGROUND
                layoutParams = params
            }
        }
        return TextView(this).apply {
            text = "RX"
            gravity = Gravity.CENTER
            textSize = 22f
            setTextColor(C_ON_ACCENT)
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFFFE08A.toInt(), 0xFFF0A92B.toInt())
            ).apply { cornerRadius = dp(16).toFloat() }
            layoutParams = params
        }
    }

    private fun langToggle(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(C_FIELD, 20, C_FIELD_STROKE, 1)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf("id" to "ID", "en" to "EN").forEach { (code, name) ->
            val active = code == lang
            val b = TextView(this).apply {
                text = name
                gravity = Gravity.CENTER
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(if (active) C_ON_ACCENT else C_MUTED)
                background = if (active) shape(C_ACCENT, 16) else null
                setPadding(dp(14), dp(6), dp(14), dp(6))
                setOnClickListener { setLang(code) }
            }
            row.addView(
                b,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        return row
    }

    // ---------- Changelog ----------
    private fun changelogText(): String = listOf(
        "v1.2  •  ${t("terbaru", "latest")}" to t(
            "• Logo di header\n• Changelog di dalam aplikasi\n• Pilihan bahasa Indonesia / English",
            "• Header logo\n• In-app changelog\n• Indonesian / English language option"
        ),
        "v1.1" to t(
            "• Tampilan baru: tema gelap modern\n• Editor pelatih: dompet dan atribut (coaching, negotiation, youth, management)\n• Tombol Set Maksimal untuk pelatih",
            "• New look: modern dark theme\n• Coach editor: wallet and attributes (coaching, negotiation, youth, management)\n• Set Max button for the coach"
        ),
        "v1.0" to t(
            "• Import dan export .imlsave (gzip)\n• Edit budget klub, wage cap, payroll, dan alokasi gaji\n• Edit pendapatan tercatat (TV, matchday, sponsor, Eropa) dan biaya operasional",
            "• Import and export .imlsave (gzip)\n• Edit club budget, wage cap, payroll and wage allocation\n• Edit recorded revenue (TV, matchday, sponsor, Europe) and operating costs"
        )
    ).joinToString("\n\n") { (version, body) -> "$version\n$body" }

    private fun showChangelog() {
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Changelog")
            .setMessage(changelogText())
            .setPositiveButton("OK", null)
            .show()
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
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF24345F.toInt(), 0xFF111827.toInt())
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), C_STROKE)
            }
        }
        container.addView(header, lp(bottom = 14))

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            chip("V$APP_VERSION  •  OFFLINE", C_ACCENT_DIM, C_ACCENT),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topRow.addView(langToggle())
        header.addView(topRow, lp())

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(makeLogo(64))
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandText.addView(tv("RXNYZ SAVE EDITOR", 21f, C_TEXT, "sans-serif-black"), lp())
        brandText.addView(
            tv(t("Editor save offline untuk eFootball Liga Utama 73", "Offline save editor for eFootball Liga Utama 73"), 12f, C_MUTED),
            lp(top = 4)
        )
        brandRow.addView(brandText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(brandRow, lp(top = 18, bottom = 18))

        header.addView(
            button("📂  Import Save (.imlsave)", C_ACCENT, C_ON_ACCENT, 0) { openSave.launch(arrayOf("*/*")) },
            lp()
        )
        header.addView(
            button("📋  Changelog", C_FIELD, C_TEXT, C_FIELD_STROKE) { showChangelog() },
            lp(top = 10)
        )

        // Club / status card
        val clubCard = newCard()
        clubHeader = tv("", 21f, C_TEXT, "sans-serif-medium")
        clubMeta = tv("", 13f, C_MUTED)
        status = chip("", C_FIELD, C_MUTED)
        clubCard.addView(clubHeader, lp())
        clubCard.addView(clubMeta, lp(top = 4))
        clubCard.addView(status, lp(top = 14, width = ViewGroup.LayoutParams.WRAP_CONTENT))

        addSection(t("💰  KEUANGAN KLUB", "💰  CLUB FINANCE"), C_ACCENT)
        addField(t("Total budget transfer (€M)", "Total transfer budget (€M)"), "club_budget")
        addField(t("Batas gaji mingguan (€K)", "Weekly wage cap (€K)"), "wage_cap")
        addField(t("Payroll mingguan (€K)", "Weekly payroll (€K)"), "payroll")
        addField(t("Dana dialokasikan ke gaji (€K)", "Funds allocated to wages (€K)"), "wage_alloc")

        addSection(t("📈  PENDAPATAN TERCATAT (€M)", "📈  RECORDED REVENUE (€M)"), C_OK)
        addField(t("Pendapatan TV", "TV revenue"), "rev_tv")
        addField(t("Tiket matchday (total)", "Matchday tickets (total)"), "rev_matchday")
        addField(t("Sponsor", "Sponsorship"), "rev_sponsor")
        addField(t("Bonus kompetisi Eropa", "European competition bonus"), "rev_europe")

        addSection(t("🏢  OPERASIONAL", "🏢  OPERATIONS"), C_BLUE)
        addField(t("Biaya operasional bulanan (€M)", "Monthly operating costs (€M)"), "ops")

        addSection(t("👔  PELATIH", "👔  COACH"), C_PURPLE)
        coachHint = tv("", 12f, C_MUTED_DIM)
        currentCard.addView(coachHint, lp(top = 4))
        addField(t("Dompet pelatih (€)", "Coach wallet (€)"), "coach_wallet")
        addField("Coaching (0–99)", "coach_coaching")
        addField("Negotiation (0–99)", "coach_negotiation")
        addField("Youth (0–99)", "coach_youth")
        addField("Management (0–99)", "coach_management")
        currentCard.addView(
            button(
                t("⚡  Set Maksimal (semua 99 + dompet 2 miliar)", "⚡  Set Max (all 99 + 2 billion wallet)"),
                C_FIELD, C_PURPLE, C_FIELD_STROKE
            ) { maxCoach() },
            lp(top = 16)
        )

        // Actions
        container.addView(
            button(t("👁  Preview Perubahan", "👁  Preview Changes"), C_CARD, C_TEXT, C_FIELD_STROKE) { preview() },
            lp(top = 4, bottom = 10)
        )
        container.addView(
            button(t("💾  Export Save Baru (.imlsave)", "💾  Export New Save (.imlsave)"), C_OK, C_ON_OK, 0) {
                exportSave.launch(exportName())
            },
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
                t(
                    "⚠️  Aplikasi ini mengedit nilai keuangan yang tersimpan di save. Beberapa pemasukan masa depan mungkin dihitung ulang oleh game.",
                    "⚠️  This app edits the finance values stored in the save. Some future income may be recalculated by the game."
                ),
                12f, C_ACCENT
            ),
            lp()
        )
        note.addView(
            tv(
                t(
                    "Selalu simpan sebagai file baru. Jangan hapus backup save asli.",
                    "Always export as a new file. Do not delete your original save backup."
                ),
                12f, C_MUTED
            ),
            lp(top = 8)
        )
        container.addView(note, lp(bottom = 18))

        val footer = tv("RXNYZ Save Editor • v$APP_VERSION", 11f, C_MUTED_DIM)
        footer.gravity = Gravity.CENTER
        container.addView(footer, lp())

        refreshState()
    }

    // Re-applies everything that depends on app state / language.
    private fun refreshState() {
        if (hasSave) {
            clubHeader.text = teamName
            clubMeta.text = t("Musim $season • Matchday $round", "Season $season • Matchday $round")
        } else {
            clubHeader.text = t("Belum ada save dibuka", "No save loaded")
            clubMeta.text = t("Import file save untuk mulai mengedit.", "Import a save file to start editing.")
        }

        val msg: String
        val kind: Int
        when (statusKey) {
            "loaded" -> {
                msg = t(
                    "Save terbaca • Klub ID $teamId • Kompetisi $compId • $loadedKb KB",
                    "Save loaded • Club ID $teamId • Competition $compId • $loadedKb KB"
                )
                kind = 1
            }
            "load_fail" -> {
                msg = t("Gagal membaca save: $statusArg", "Failed to read save: $statusArg")
                kind = 2
            }
            "export_ok" -> {
                msg = t("Export selesai • $statusArg", "Export done • $statusArg")
                kind = 1
            }
            "export_fail" -> {
                msg = t("Export gagal: $statusArg", "Export failed: $statusArg")
                kind = 2
            }
            else -> {
                msg = t("Menunggu file save", "Waiting for a save file")
                kind = 0
            }
        }
        setStatus(msg, kind)

        coachHint.text = when {
            !hasSave -> t("Import save untuk mengedit data pelatih.", "Import a save to edit the coach.")
            hasCoach -> t(
                "Atribut 0–99 • Dompet di atas 2.147.483.647 bisa tampil aneh di game, tes pakai salinan",
                "Attributes 0–99 • A wallet above 2,147,483,647 may display oddly in-game, test on a copy"
            )
            else -> t("Data pelatih tidak ditemukan di save ini.", "No coach data found in this save.")
        }

        setEditorEnabled(editorEnabled)
        setCoachEnabled(editorEnabled && hasCoach)
    }

    private fun addSection(title: String, accent: Int) {
        currentCard = newCard()
        val head = tv(title, 13f, accent, "sans-serif-medium")
        head.letterSpacing = 0.1f
        currentCard.addView(head, lp(bottom = 2))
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
            hint = t("Masukkan nilai", "Enter a value")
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

    private fun setCoachEnabled(enabled: Boolean) {
        COACH_KEYS.forEach {
            fields[it]?.isEnabled = enabled
            fields[it]?.alpha = if (enabled) 1f else 0.45f
        }
    }

    private fun maxCoach() {
        if (coach == null) {
            Toast.makeText(
                this,
                t("Import save dengan data pelatih dulu", "Import a save with coach data first"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        fields["coach_wallet"]?.setText("2000000000")
        fields["coach_coaching"]?.setText("99")
        fields["coach_negotiation"]?.setText("99")
        fields["coach_youth"]?.setText("99")
        fields["coach_management"]?.setText("99")
    }

    // Keep the original number type (int/long vs double) when writing a value back.
    private fun putNum(obj: JSONObject, key: String, value: Double) {
        if (obj.opt(key) is Double) obj.put(key, value) else obj.put(key, Math.round(value))
    }

    // ---------- Logic ----------
    private fun loadSave(uri: Uri) {
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error(t("File tidak dapat dibaca", "Could not read the file"))
            val decoded = if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            } else bytes
            val parsed = JSONObject(decoded.toString(Charsets.UTF_8))
            require(parsed.optString("format") == "73ml-save") {
                t("Format bukan 73ml-save yang dikenali.", "Not a recognized 73ml-save format.")
            }
            val meta = parsed.getJSONObject("meta")
            val summary = parsed.getJSONObject("summary")
            val newTeamId = summary.opt("team").toString()
            val newCompId = summary.opt("comp").toString()
            val financeText = meta.optString("iml_finance_v1")
            val worldText = meta.optString("iml_world_lg_$newCompId")
            require(financeText.isNotBlank() && worldText.isNotBlank()) {
                t("Data finance/world league tidak ditemukan.", "Finance/world league data not found.")
            }
            val f = JSONObject(financeText)
            val w = JSONObject(worldText)
            val clubs = w.getJSONObject("clubs")
            val c = clubs.getJSONObject(newTeamId)

            teamId = newTeamId
            compId = newCompId
            rootJson = parsed
            finance = f
            world = w
            club = c
            ledger = f.optJSONArray("ledger") ?: JSONArray()
            teamName = c.optString("name", summary.optString("team_name", "Unknown club"))

            put("club_budget", f.optDouble("budget", c.optDouble("budget", 0.0)))
            put("wage_cap", c.optDouble("wage_cap", 0.0))
            put("payroll", c.optDouble("payroll", 0.0))
            put("wage_alloc", f.optDouble("wage_alloc", 0.0))
            put("ops", f.optDouble("ops", 0.0))
            put("rev_tv", sumLedger("tv"))
            put("rev_matchday", sumLedger("matchday"))
            put("rev_sponsor", sumLedger("sponsor"))
            put("rev_europe", sumLedger("europe"))

            val coachText = meta.optString("iml_coach_v1")
            val co: JSONObject? = try {
                if (coachText.isNotBlank()) JSONObject(coachText) else null
            } catch (e: Exception) {
                null
            }
            coach = co
            val attrs = co?.optJSONObject("attributes")
            val wallet = co?.optJSONObject("wallet")
            if (wallet != null) put("coach_wallet", wallet.optDouble("balance_eur", 0.0))
            if (attrs != null) {
                put("coach_coaching", attrs.optDouble("coaching", 0.0))
                put("coach_negotiation", attrs.optDouble("negotiation", 0.0))
                put("coach_youth", attrs.optDouble("youth", 0.0))
                put("coach_management", attrs.optDouble("management", 0.0))
            }

            hasSave = true
            hasCoach = co != null && attrs != null && wallet != null
            season = summary.optInt("season")
            round = summary.optInt("round")
            loadedKb = decoded.size / 1024
            editorEnabled = true
            statusKey = "loaded"
            statusArg = ""
            refreshState()
            Toast.makeText(this, t("Save berhasil diimport", "Save imported"), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            rootJson = null
            hasSave = false
            hasCoach = false
            coach = null
            editorEnabled = false
            statusKey = "load_fail"
            statusArg = e.message ?: ""
            refreshState()
            Toast.makeText(
                this,
                t("File tidak dikenali atau rusak", "Unrecognized or corrupted file"),
                Toast.LENGTH_LONG
            ).show()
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
        fields[key]?.setText(String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.'))
    }

    private fun read(key: String): Double {
        val raw = fields[key]?.text?.toString()?.trim().orEmpty()
        return raw.toDoubleOrNull()
            ?: throw IllegalArgumentException(t("Nilai tidak valid: $key", "Invalid value: $key"))
    }

    private fun preview() {
        try {
            val lines = listOf(
                "${t("Transfer budget klub", "Club transfer budget")}: €${read("club_budget")}M",
                "${t("Batas gaji mingguan", "Weekly wage cap")}: €${read("wage_cap")}K",
                "Payroll: €${read("payroll")}K",
                "${t("Alokasi gaji", "Wage allocation")}: €${read("wage_alloc")}K",
                "TV: €${read("rev_tv")}M",
                "Matchday: €${read("rev_matchday")}M",
                "Sponsor: €${read("rev_sponsor")}M",
                "${t("Bonus Eropa", "European bonus")}: €${read("rev_europe")}M",
                "${t("Operasional", "Operations")}: €${read("ops")}M"
            ) + if (coach != null) listOf(
                "${t("Dompet pelatih", "Coach wallet")}: €${read("coach_wallet")}",
                "Coaching: ${read("coach_coaching")}",
                "Negotiation: ${read("coach_negotiation")}",
                "Youth: ${read("coach_youth")}",
                "Management: ${read("coach_management")}"
            ) else emptyList<String>()
            val warn = if (coach != null && read("coach_wallet") > INT_LIMIT)
                "\n\n" + t(
                    "⚠ Dompet pelatih di atas 2.147.483.647. Tes dulu di game pakai salinan save.",
                    "⚠ Coach wallet is above 2,147,483,647. Test in-game on a copy of the save first."
                )
            else ""
            android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(t("Preview nilai yang akan disimpan", "Values that will be saved"))
                .setMessage(lines.joinToString("\n") + warn)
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
            val parsed = rootJson ?: error(t("Import save terlebih dahulu", "Import a save first"))
            val f = finance ?: error(t("Finance tidak tersedia", "Finance data unavailable"))
            val w = world ?: error(t("World data tidak tersedia", "World data unavailable"))
            val c = club ?: error(t("Data klub tidak tersedia", "Club data unavailable"))
            val arr = ledger ?: JSONArray()

            val budget = read("club_budget")
            val cap = read("wage_cap")
            val payrollValue = read("payroll")
            val allocation = read("wage_alloc")
            require(budget >= 0 && cap >= 0 && payrollValue >= 0 && allocation >= 0) {
                t("Nilai keuangan tidak boleh negatif.", "Finance values must not be negative.")
            }

            val co = coach
            if (co != null) {
                val attrs = co.optJSONObject("attributes")
                    ?: error(t("Atribut pelatih tidak ditemukan", "Coach attributes not found"))
                val wallet = co.optJSONObject("wallet")
                    ?: error(t("Dompet pelatih tidak ditemukan", "Coach wallet not found"))
                val walletValue = read("coach_wallet")
                require(walletValue >= 0 && walletValue <= MAX_WALLET) {
                    t(
                        "Dompet pelatih harus 0 sampai 9.007.199.254.740.991.",
                        "Coach wallet must be between 0 and 9,007,199,254,740,991."
                    )
                }
                val names = listOf("coaching", "negotiation", "youth", "management")
                val values = names.map { read("coach_$it") }
                require(values.all { it >= 0 && it <= 99 }) {
                    t("Atribut pelatih harus 0 sampai 99.", "Coach attributes must be between 0 and 99.")
                }
                names.forEachIndexed { i, n -> putNum(attrs, n, values[i]) }
                putNum(wallet, "balance_eur", walletValue)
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
            if (co != null) meta.put("iml_coach_v1", co.toString())

            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { gz ->
                gz.write(parsed.toString().toByteArray(Charsets.UTF_8))
            }
            contentResolver.openOutputStream(uri, "w")?.use { it.write(out.toByteArray()) }
                ?: error(t("Tidak dapat menulis file tujuan", "Could not write the destination file"))
            statusKey = "export_ok"
            statusArg = uri.lastPathSegment ?: ""
            refreshState()
            Toast.makeText(
                this,
                t("Save baru berhasil diekspor", "New save exported successfully"),
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            statusKey = "export_fail"
            statusArg = e.message ?: ""
            refreshState()
            Toast.makeText(
                this,
                t("Export gagal: ", "Export failed: ") + (e.message ?: ""),
                Toast.LENGTH_LONG
            ).show()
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
