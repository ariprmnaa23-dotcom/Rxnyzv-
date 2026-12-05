package com.rxnyz.saveeditor

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.max

private const val APP_VERSION = "1.9.1"

// Remote config: edit config.json in the GitHub repo and every installed app picks it up.
private const val CONFIG_URL = "https://raw.githubusercontent.com/ariprmnaa23-dotcom/Rxnyzv-/main/config.json"

// ---------- Palette (defaults; the remote "theme" block can override these) ----------
private val D_BG = 0xFF0A0E16.toInt()
private val D_CARD = 0xFF121926.toInt()
private val D_STROKE = 0xFF1F2A3F.toInt()
private val D_FIELD = 0xFF0C111B.toInt()
private val D_FIELD_STROKE = 0xFF26324A.toInt()
private val D_TEXT = 0xFFF1F4FA.toInt()
private val D_MUTED = 0xFF8D99B0.toInt()
private val D_MUTED_DIM = 0xFF55617A.toInt()
private val D_ACCENT = 0xFFFFC94A.toInt()
private val D_ACCENT_DIM = 0xFF3A3017.toInt()
private val D_ON_ACCENT = 0xFF1A1405.toInt()
private val D_OK = 0xFF3DDC97.toInt()
private val D_OK_DIM = 0xFF123226.toInt()
private val D_ON_OK = 0xFF06210F.toInt()
private val D_WARN_DIM = 0xFF2A2312.toInt()
private val D_HEAD1 = 0xFF24345F.toInt()
private val D_HEAD2 = 0xFF111827.toInt()
private val WHITE = 0xFFFFFFFF.toInt()
private val BLACK = 0xFF000000.toInt()

private var C_BG = D_BG
private var C_CARD = D_CARD
private var C_STROKE = D_STROKE
private var C_FIELD = D_FIELD
private var C_FIELD_STROKE = D_FIELD_STROKE
private var C_TEXT = D_TEXT
private var C_MUTED = D_MUTED
private var C_MUTED_DIM = D_MUTED_DIM
private var C_ACCENT = D_ACCENT
private var C_ACCENT_DIM = D_ACCENT_DIM
private var C_ON_ACCENT = D_ON_ACCENT
private var C_OK = D_OK
private var C_OK_DIM = D_OK_DIM
private var C_ON_OK = D_ON_OK
private var C_WARN_DIM = D_WARN_DIM
private var C_HEAD1 = D_HEAD1
private var C_HEAD2 = D_HEAD2

private val C_ERR = 0xFFFF7A7A.toInt()
private val C_ERR_DIM = 0xFF3A1A1F.toInt()
private val C_BLUE = 0xFF6EA8FF.toInt()
private val C_PURPLE = 0xFFB794F6.toInt()
private val C_ORANGE = 0xFFFF9F6B.toInt()

// Mix of two colors: a * t + b * (1 - t)
private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(x: Int, y: Int) = (x * t + y * (1f - t)).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or
        (ch(Color.red(a), Color.red(b)) shl 16) or
        (ch(Color.green(a), Color.green(b)) shl 8) or
        ch(Color.blue(a), Color.blue(b))
}

private fun lum(c: Int): Float =
    (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

private fun parseColor(s: String?): Int? = try {
    if (s.isNullOrBlank()) null else (Color.parseColor(s.trim()) or BLACK)
} catch (e: Exception) {
    null
}

private fun applyTheme(theme: JSONObject?) {
    C_BG = D_BG; C_CARD = D_CARD; C_STROKE = D_STROKE; C_FIELD = D_FIELD
    C_FIELD_STROKE = D_FIELD_STROKE; C_TEXT = D_TEXT; C_MUTED = D_MUTED; C_MUTED_DIM = D_MUTED_DIM
    C_ACCENT = D_ACCENT; C_ACCENT_DIM = D_ACCENT_DIM; C_ON_ACCENT = D_ON_ACCENT
    C_OK = D_OK; C_OK_DIM = D_OK_DIM; C_ON_OK = D_ON_OK; C_WARN_DIM = D_WARN_DIM
    C_HEAD1 = D_HEAD1; C_HEAD2 = D_HEAD2
    if (theme == null) return

    val bg = parseColor(theme.optString("bg"))
    val card = parseColor(theme.optString("card"))
    val accent = parseColor(theme.optString("accent"))
    val ok = parseColor(theme.optString("ok"))
    val text = parseColor(theme.optString("text"))

    if (bg != null) C_BG = bg
    if (card != null) C_CARD = card
    if (accent != null) C_ACCENT = accent
    if (ok != null) C_OK = ok
    if (text != null) C_TEXT = text

    if (bg != null || card != null) {
        C_FIELD = mix(C_BG, C_CARD, 0.5f)
        C_STROKE = mix(WHITE, C_CARD, 0.08f)
        C_FIELD_STROKE = mix(WHITE, C_CARD, 0.14f)
    }
    if (bg != null || text != null) {
        C_MUTED = mix(C_TEXT, C_BG, 0.55f)
        C_MUTED_DIM = mix(C_TEXT, C_BG, 0.3f)
    }
    if (accent != null || bg != null) {
        C_ACCENT_DIM = mix(C_ACCENT, C_BG, 0.18f)
        C_WARN_DIM = mix(C_ACCENT, C_BG, 0.10f)
    }
    if (accent != null) C_ON_ACCENT = if (lum(C_ACCENT) > 0.55f) D_ON_ACCENT else WHITE
    if (ok != null || bg != null) C_OK_DIM = mix(C_OK, C_BG, 0.15f)
    if (ok != null) C_ON_OK = if (lum(C_OK) > 0.55f) D_ON_OK else WHITE
    if (accent != null || bg != null || card != null) {
        C_HEAD1 = mix(C_ACCENT, C_BG, 0.22f)
        C_HEAD2 = mix(C_BG, C_CARD, 0.5f)
    }
}

// Largest integer a double (and JSON in JS) represents exactly.
private const val MAX_WALLET = 9007199254740991.0
private const val INT_LIMIT = 2147483647.0
private class StatSlot(val idx: Int, val id: String, val en: String)

// Attribute slots inside gameplayers[].json.parameters, grouped like the in-game rating screen.
private val STAT_GROUPS: List<Triple<String, String, List<StatSlot>>> = listOf(
    Triple("Kiper", "Goalkeeping", listOf(
        StatSlot(16, "Insting kiper", "GK awareness"), StatSlot(29, "Menangkap bola", "GK catching"),
        StatSlot(30, "Membuang bola", "GK clearing"), StatSlot(31, "Refleks", "GK reflexes"),
        StatSlot(32, "Jangkauan", "GK reach")
    )),
    Triple("Menyerang", "Attacking", listOf(
        StatSlot(14, "Insting menyerang", "Offensive awareness"), StatSlot(17, "Menggiring bola", "Dribbling"),
        StatSlot(18, "Kontrol bola", "Ball control"), StatSlot(19, "Kontrol ketat", "Tight possession"),
        StatSlot(20, "Penyelesaian", "Finishing"), StatSlot(23, "Sundulan", "Heading"),
        StatSlot(27, "Bola mati", "Place kicking"), StatSlot(28, "Lengkungan", "Curl")
    )),
    Triple("Umpan", "Passing", listOf(
        StatSlot(21, "Umpan bawah", "Low pass"), StatSlot(22, "Umpan lambung", "Lofted pass")
    )),
    Triple("Bertahan", "Defending", listOf(
        StatSlot(15, "Insting bertahan", "Defensive awareness"), StatSlot(24, "Merebut bola", "Ball winning"),
        StatSlot(25, "Agresi", "Aggression"), StatSlot(26, "Keterlibatan bertahan", "Defensive engagement")
    )),
    Triple("Fisik", "Physical", listOf(
        StatSlot(34, "Kecepatan", "Speed"), StatSlot(38, "Akselerasi", "Acceleration"),
        StatSlot(35, "Kontak fisik", "Physical contact"), StatSlot(36, "Kontrol badan", "Balance"),
        StatSlot(37, "Tenaga tembakan", "Kicking power"), StatSlot(39, "Lompatan", "Jumping"),
        StatSlot(40, "Stamina", "Stamina")
    ))
)
private val ALL_STAT_SLOTS: List<Int> = STAT_GROUPS.flatMap { g -> g.third.map { it.idx } }
private const val STAT_MAX = 255
private const val SQUAD_MAX = 23

private val FIN_KEYS = listOf(
    "club_budget", "wage_cap", "payroll", "wage_alloc", "ops",
    "rev_tv", "rev_matchday", "rev_sponsor", "rev_europe"
)
private val COACH_KEYS = listOf("coach_name", "coach_wallet", "coach_coaching", "coach_negotiation", "coach_youth", "coach_management")

class MainActivity : ComponentActivity() {
    private var rootJson: JSONObject? = null
    private var finance: JSONObject? = null
    private var world: JSONObject? = null
    private var club: JSONObject? = null
    private var ledger: JSONArray? = null
    private var coach: JSONObject? = null
    private class SquadP(val card: Long, val name: String, val pos: String, val ovr: Int, val params: IntArray)
    private var squadPlayers: List<SquadP> = emptyList()
    private val statEdits = HashMap<Long, HashMap<Int, Int>>()
    private var statsBox: LinearLayout? = null
    private var squadState: LinkedHashMap<Long, Int>? = null
    private var squadDirty = false
    private val lineupCards = ArrayList<Long>()
    private val replacedBy = HashMap<Long, Long>()
    private var squadBox: LinearLayout? = null
    private var worldKey = ""
    private var finOk = false
    private var teamId = ""
    private var compId = ""
    private var teamName = "Unknown club"

    // UI / app state (kept so the screen can be rebuilt when language or remote config changes)
    private var lang = "id"
    private var hasSave = false
    private var hasCoach = false
    private var editorEnabled = false
    private var season = 0
    private var round = 0
    private var loadedKb = 0
    private var statusKey = "idle"
    private var statusArg = ""

    // Remote config
    private var cfg: JSONObject? = null
    private var updateDialogShown = false

    // Running animations (cancelled on rebuild/destroy, paused while the app is in the background)
    private val anims = mutableListOf<ValueAnimator>()
    private var entranceDone = false

    private val fields = linkedMapOf<String, EditText>()
    private lateinit var status: TextView
    private lateinit var clubHeader: TextView
    private lateinit var clubMeta: TextView
    private var coachHint: TextView? = null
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
        val prefs = prefs()
        val saved = prefs.getString("lang", null)
        val sys = Locale.getDefault().language
        lang = saved ?: if (sys == "in" || sys == "id") "id" else "en"

        // Use the last config we saw (works offline), then refresh from the server.
        val cached = prefs.getString("cfg", null)
        if (cached != null) {
            try { applyConfig(JSONObject(cached)) } catch (e: Exception) { applyConfig(null) }
        }
        buildUi()
        fetchConfig()
    }

    override fun onPause() {
        super.onPause()
        anims.forEach { it.pause() }
    }

    override fun onResume() {
        super.onResume()
        anims.forEach { it.resume() }
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        anims.clear()
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences("rxnyz", android.content.Context.MODE_PRIVATE)

    // ---------- Language ----------
    private fun t(id: String, en: String): String = if (lang == "en") en else id

    private fun setLang(code: String) {
        if (code == lang) return
        lang = code
        prefs().edit().putString("lang", code).apply()
        rebuildUi()
    }

    private fun rebuildUi() {
        val values = fields.mapValues { it.value.text.toString() }
        val oldScroll = container.parent as? ScrollView
        val scrollY = oldScroll?.scrollY ?: 0
        fields.clear()
        buildUi()
        values.forEach { (k, v) -> fields[k]?.setText(v) }
        fillCoachFields()
        val newScroll = container.parent as? ScrollView
        newScroll?.post { newScroll.scrollTo(0, scrollY) }
    }

    // ---------- Remote config ----------
    private fun applyConfig(json: JSONObject?) {
        cfg = json
        applyTheme(json?.optJSONObject("theme"))
    }

    // Text that can be a plain string or {"id": "...", "en": "..."}
    private fun cfgText(key: String): String {
        val v = cfg?.opt(key) ?: return ""
        return when (v) {
            is String -> v
            is JSONObject -> v.optString(lang, v.optString("en", ""))
            else -> ""
        }
    }

    // ---------- Add player ----------
    private class PRec(
        val file: String,
        val pid: String,
        val name: String,
        val norm: String,
        val pos: String,
        val ovr: Int,
        val club: Int,
        val clubName: String,
        val value: Double,
        val card: Long
    )

    private class Pending(val rec: PRec, val shirt: Int, val fee: Double, val variant: Long = 0L)

    private var playerIndex: List<PRec>? = null
    private var indexGen = 0
    private val pending = mutableListOf<Pending>()
    private var searchText = ""
    private var resultLimit = 20
    private var searchInput: EditText? = null
    private var resultsBox: LinearLayout? = null
    private var queueBox: LinearLayout? = null

    private fun showSquadCard(): Boolean = cfg?.optBoolean("show_squad", true) ?: true
    private fun showStatsCard(): Boolean = cfg?.optBoolean("show_stats", true) ?: true
    private fun showAddCard(): Boolean = cfg?.optBoolean("show_add_player", true) ?: true

    // Lowercase and strip accents so "vinicius" finds "Vinícius".
    private fun norm(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)

    private fun money(v: Double): String = String.format(Locale.US, "%.1f", v)

    // Reads the world player databases stored in the save, in the background.
    private fun startIndexing() {
        val root = rootJson ?: return
        val gen = ++indexGen
        val team = teamId.toIntOrNull() ?: -1
        val files = HashMap<String, String>()
        val owned = HashSet<Long>()
        try {
            val meta = root.getJSONObject("meta")
            val keys = meta.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == "iml_world_v1" || k.startsWith("iml_world_lg_")) files[k] = meta.getString(k)
            }
            val rows = root.getJSONObject("tables").getJSONObject("gameplayers").getJSONArray("rows")
            for (i in 0 until rows.length()) owned.add(rows.getJSONArray(i).getLong(0))
        } catch (e: Exception) {
            playerIndex = emptyList()
            refreshResults()
            return
        }
        playerIndex = null
        refreshResults()
        Thread {
            val list: List<PRec> = try {
                buildIndex(files, owned, team)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || gen != indexGen) return@runOnUiThread
                playerIndex = list
                refreshResults()
            }
        }.start()
    }

    private fun buildIndex(files: Map<String, String>, owned: Set<Long>, team: Int): List<PRec> {
        val byCard = HashMap<Long, PRec>()
        val noCard = ArrayList<PRec>()
        for ((file, text) in files) {
            val d = try {
                JSONObject(text)
            } catch (e: Exception) {
                continue
            }
            val players = d.optJSONObject("players") ?: continue
            val clubs = d.optJSONObject("clubs")
            val keys = players.keys()
            while (keys.hasNext()) {
                val pid = keys.next()
                val rec = players.optJSONObject(pid) ?: continue
                val card = if (rec.isNull("card")) 0L else rec.optLong("card", 0L)
                if (card != 0L && owned.contains(card)) continue
                val clubId = rec.optInt("club", 0)
                if (clubId == team) continue
                val name = rec.optString("name", "")
                if (name.isBlank()) continue
                val clubName = clubs?.optJSONObject(clubId.toString())?.optString("name", "") ?: ""
                val posRaw = if (rec.isNull("pos")) "" else rec.optString("pos", "")
                val pos = posRaw.ifBlank {
                    when (rec.optString("grp", "")) {
                        "G" -> "GK"
                        "D" -> "DF"
                        "M" -> "MF"
                        "F" -> "FW"
                        else -> "?"
                    }
                }
                val r = PRec(
                    file, pid, name, norm(name), pos, if (rec.isNull("ovr")) 0 else rec.optInt("ovr", 0),
                    clubId, clubName.ifBlank { "#$clubId" }, rec.optDouble("value", 0.0), card
                )
                if (card == 0L) noCard.add(r) else byCard[card] = r
            }
        }
        return byCard.values.toList() + noCard
    }

    // ---------- Squad manager (the game accepts at most SQUAD_MAX players in the squad list) ----------
    // The lineup lives in match_plan_settings.order: slot -> index into player_list (255 = empty).
    private fun readLineup(root: JSONObject): List<Long> {
        val out = ArrayList<Long>()
        try {
            val row = root.getJSONObject("tables").getJSONObject("squads").getJSONArray("rows").getJSONArray(0)
            val sd = JSONObject(row.getString(1)).getJSONObject("squad_data")
            val pl = sd.getJSONArray("player_list")
            val order = sd.getJSONObject("squad_gameplan").getJSONObject("match_plan_settings").getJSONArray("order")
            for (i in 0 until order.length()) {
                val idx = order.optInt(i, 255)
                out.add(if (idx in 0 until pl.length()) pl.getJSONObject(idx).getJSONObject("gameplayer_id").getLong("id") else 0L)
            }
        } catch (e: Exception) {
            out.clear()
        }
        return out
    }

    private fun loadSquadState(root: JSONObject) {
        squadDirty = false
        replacedBy.clear()
        lineupCards.clear()
        lineupCards.addAll(readLineup(root))
        squadState = try {
            val row = root.getJSONObject("tables").getJSONObject("squads").getJSONArray("rows").getJSONArray(0)
            val pl = JSONObject(row.getString(1)).getJSONObject("squad_data").getJSONArray("player_list")
            val m = LinkedHashMap<Long, Int>()
            for (i in 0 until pl.length()) {
                val e = pl.getJSONObject(i)
                m[e.getJSONObject("gameplayer_id").getLong("id")] = e.optInt("uniform_number", 0)
            }
            m
        } catch (e: Exception) {
            null
        }
    }

    private fun squadName(card: Long): String {
        val p = squadPlayers.firstOrNull { it.card == card } ?: return "Card $card"
        return "${p.name} (${p.pos.ifBlank { "?" }} ${p.ovr})"
    }

    private fun buildSquadCard() {
        addSection(t("👥  KELOLA SKUAD", "👥  MANAGE SQUAD"), C_BLUE)
        currentCard.addView(
            tv(
                t(
                    "Game hanya menerima $SQUAD_MAX pemain di daftar skuad. Pemain lain tetap milik lu (di luar skuad) dan bisa ditukar ke sini.",
                    "The game accepts only $SQUAD_MAX players in the squad list. Other players stay yours (outside the squad) and can be swapped in here."
                ),
                12f, C_MUTED_DIM
            ),
            lp(top = 4)
        )
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        squadBox = box
        currentCard.addView(box, lp(top = 8))
        refreshSquad()
    }

    private fun refreshSquad() {
        val box = squadBox ?: return
        box.removeAllViews()
        val st = squadState
        if (!hasSave || st == null) {
            box.addView(tv(t("Import save untuk mengelola skuad.", "Import a save to manage the squad."), 12f, C_MUTED_DIM), lp(top = 4))
            return
        }
        val over = st.size > SQUAD_MAX
        box.addView(
            tv(
                "${st.size} / $SQUAD_MAX " + t("pemain di skuad", "players in squad"),
                14f, if (over) C_ERR else C_OK, "sans-serif-medium"
            ),
            lp(top = 4)
        )
        if (over) {
            box.addView(
                tv(
                    t(
                        "Skuad melebihi $SQUAD_MAX, game akan gagal masuk match. Rapikan dulu sebelum export.",
                        "The squad is over $SQUAD_MAX, the game will fail to start a match. Fix it before exporting."
                    ),
                    12f, C_ERR
                ),
                lp(top = 4)
            )
            box.addView(
                button(t("🧹  Rapikan ke $SQUAD_MAX", "🧹  Trim to $SQUAD_MAX"), C_FIELD, C_ERR, C_FIELD_STROKE) { trimSquad() },
                lp(top = 8)
            )
        }
        fun addRow(card: Long, label: String, inSquad: Boolean) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = RippleDrawable(
                    ColorStateList.valueOf(0x22FFFFFF),
                    shape(C_FIELD, 12, C_FIELD_STROKE, 1),
                    null
                )
                setOnClickListener { squadActions(card, inSquad) }
            }
            row.addView(
                tv(label, 13f, if (inSquad) C_TEXT else C_MUTED),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            row.addView(tv("›", 20f, C_MUTED_DIM))
            box.addView(row, lp(top = 6))
        }
        st.entries.sortedBy { it.value }.forEach { (card, u) -> addRow(card, "#$u  ${squadName(card)}", true) }
        val outside = squadPlayers.filter { it.card !in st }.sortedByDescending { it.ovr }
        if (outside.isNotEmpty()) {
            box.addView(
                tv(t("DI LUAR SKUAD (${outside.size})", "OUTSIDE THE SQUAD (${outside.size})"), 11f, C_MUTED, "sans-serif-medium"),
                lp(top = 14)
            )
            outside.forEach { addRow(it.card, squadName(it.card), false) }
        }
    }

    private fun squadActions(card: Long, inSquad: Boolean) {
        val st = squadState ?: return
        val labels = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        if (inSquad) {
            labels.add(t("Tukar dengan pemain di luar skuad…", "Swap with a player outside the squad…"))
            acts.add {
                val outs = squadPlayers.filter { it.card !in st }.sortedByDescending { it.ovr }.map { it.card }
                pickCard(t("Masuk menggantikan", "Comes in for") + " " + squadName(card), outs) { o -> swapSquad(o, card) }
            }
            labels.add(t("Keluarkan dari skuad", "Remove from the squad"))
            acts.add {
                st.remove(card)
                squadDirty = true
                refreshSquad()
            }
        } else {
            if (st.size < SQUAD_MAX) {
                labels.add(t("Masukkan ke skuad (slot kosong)", "Add to the squad (free slot)"))
                acts.add {
                    val u = (1..SQUAD_MAX).firstOrNull { it !in st.values } ?: 0
                    if (u > 0) {
                        st[card] = u
                        squadDirty = true
                        refreshSquad()
                    }
                }
            }
            labels.add(t("Tukar dengan pemain di skuad…", "Swap with a squad player…"))
            acts.add {
                val ins = st.entries.sortedBy { it.value }.map { it.key }
                pickCard(t("Menggantikan siapa?", "Replace whom?") + " (" + squadName(card) + ")", ins) { i -> swapSquad(card, i) }
            }
        }
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(squadName(card))
            .setItems(labels.toTypedArray()) { _, which -> acts[which]() }
            .show()
    }

    private fun pickCard(title: String, cards: List<Long>, onPick: (Long) -> Unit) {
        if (cards.isEmpty()) {
            Toast.makeText(this, t("Tidak ada pilihan", "Nothing to choose"), Toast.LENGTH_SHORT).show()
            return
        }
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setItems(cards.map { squadName(it) }.toTypedArray()) { _, which -> onPick(cards[which]) }
            .setNegativeButton(t("Batal", "Cancel"), null)
            .show()
    }

    // Player `incoming` takes the squad slot of player `outgoing`.
    private fun swapSquad(incoming: Long, outgoing: Long) {
        val st = squadState ?: return
        val slot = st.remove(outgoing) ?: return
        st[incoming] = slot
        replacedBy[outgoing] = incoming
        squadDirty = true
        refreshSquad()
        Toast.makeText(this, t("Skuad diubah. Tekan Export untuk menyimpan.", "Squad changed. Press Export to save."), Toast.LENGTH_SHORT).show()
    }

    // Keeps the players the lineup uses first (starters, then bench), so the lineup is not broken.
    private fun trimSquad() {
        val st = squadState ?: return
        val info = squadPlayers.associateBy { it.card }
        val keep = LinkedHashSet<Long>()
        for (c in lineupCards) {
            if (keep.size >= SQUAD_MAX) break
            if (c != 0L && c in st) keep.add(c)
        }
        val rest = st.entries.sortedBy { it.value }.map { it.key }.filter { it !in keep }
            .sortedByDescending { info[it]?.ovr ?: 0 }
        for (c in rest) {
            if (keep.size >= SQUAD_MAX) break
            keep.add(c)
        }
        val nm = LinkedHashMap<Long, Int>()
        var n = 1
        keep.forEach { nm[it] = n++ }
        squadState = nm
        squadDirty = true
        refreshSquad()
    }

    // Rewrites player_list (contiguous slots 1..n) and the lineup order so every slot keeps its player.
    private fun applySquadState(root: JSONObject) {
        val st = squadState ?: return
        if (!squadDirty) return
        require(st.size <= SQUAD_MAX) {
            t("Skuad lebih dari $SQUAD_MAX pemain.", "The squad has more than $SQUAD_MAX players.")
        }
        val tables = root.getJSONObject("tables")
        val row = tables.getJSONObject("squads").getJSONArray("rows").getJSONArray(0)
        val sq = JSONObject(row.getString(1))
        val sd = sq.getJSONObject("squad_data")
        val oldList = sd.getJSONArray("player_list")
        val oldCards = ArrayList<Long>()
        for (i in 0 until oldList.length()) oldCards.add(oldList.getJSONObject(i).getJSONObject("gameplayer_id").getLong("id"))
        val mps = sd.getJSONObject("squad_gameplan").getJSONObject("match_plan_settings")
        val order = mps.getJSONArray("order")

        val newCards = st.entries.sortedBy { it.value }.map { it.key }
        val newIndex = HashMap<Long, Int>()
        newCards.forEachIndexed { i, c -> newIndex[c] = i }

        // Rebuild the lineup: each slot keeps its player (following swaps), unplaced players fill empty slots.
        val newOrder = IntArray(order.length()) { 255 }
        val placed = HashSet<Long>()
        for (slot in 0 until order.length()) {
            val oi = order.optInt(slot, 255)
            if (oi !in oldCards.indices) continue
            var card = oldCards[oi]
            var guard = 0
            while (card !in newIndex && replacedBy.containsKey(card) && guard < 60) {
                card = replacedBy[card]!!
                guard++
            }
            val ni = newIndex[card]
            if (ni != null && placed.add(card)) newOrder[slot] = ni
        }
        for (c in newCards) {
            if (c in placed) continue
            val free = newOrder.indices.firstOrNull { newOrder[it] == 255 } ?: break
            newOrder[free] = newIndex[c]!!
            placed.add(c)
        }
        for (i in newOrder.indices) order.put(i, newOrder[i])

        val rows = tables.getJSONObject("gameplayers").getJSONArray("rows")
        val serials = HashMap<Long, Long>()
        for (i in 0 until rows.length()) {
            val r = rows.getJSONArray(i)
            val card = r.getLong(0)
            serials[card] = r.getLong(1)
            val j = JSONObject(r.getString(2))
            val want = (newIndex[card] ?: -1) + 1
            if (j.optInt("uniform_number", 0) != want) {
                j.put("uniform_number", want)
                r.put(2, j.toString())
            }
        }
        val list = JSONArray()
        newCards.forEachIndexed { i, card ->
            val serial = serials[card] ?: return@forEachIndexed
            list.put(
                JSONObject()
                    .put("gameplayer_id", JSONObject().put("id", card).put("serial", serial))
                    .put("uniform_number", i + 1)
            )
        }
        sd.put("player_list", list)
        row.put(1, sq.toString())
    }

    // ---------- Player stats editor ----------
    private fun loadSquadPlayers(root: JSONObject) {
        val list = ArrayList<SquadP>()
        try {
            val meta = root.getJSONObject("meta")
            val names = HashMap<Long, JSONObject>()
            val v1 = JSONObject(meta.optString("iml_world_v1").ifBlank { "{}" })
            val pl = v1.optJSONObject("players")
            if (pl != null) {
                val ks = pl.keys()
                while (ks.hasNext()) {
                    val rec = pl.optJSONObject(ks.next()) ?: continue
                    val c = if (rec.isNull("card")) 0L else rec.optLong("card", 0L)
                    if (c != 0L) names[c] = rec
                }
            }
            val rows = root.getJSONObject("tables").getJSONObject("gameplayers").getJSONArray("rows")
            for (i in 0 until rows.length()) {
                val r = rows.getJSONArray(i)
                val card = r.getLong(0)
                val j = JSONObject(r.getString(2))
                val pa = j.optJSONArray("parameters") ?: continue
                val params = IntArray(pa.length()) { pa.optInt(it, 0) }
                val w = names[card]
                val pos = if (w == null || w.isNull("pos")) "" else w.optString("pos", "")
                list.add(SquadP(card, w?.optString("name", "")?.ifBlank { null } ?: "Card $card", pos, j.optInt("_overall", 0), params))
            }
        } catch (e: Exception) {
            list.clear()
        }
        squadPlayers = list
    }

    private fun buildStatsCard() {
        addSection(t("📊  STATISTIK PEMAIN", "📊  PLAYER STATS"), C_OK)
        currentCard.addView(
            tv(
                t(
                    "Edit atribut pemain di skuad lu. Nilai bisa di atas 99 (game menampilkan sampai 3 digit). OVR dihitung ulang oleh game.",
                    "Edit the attributes of the players in your squad. Values can go above 99 (the game shows up to 3 digits). The game recalculates OVR."
                ),
                12f, C_MUTED_DIM
            ),
            lp(top = 4)
        )
        val allIn = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(C_TEXT)
            setHintTextColor(C_MUTED_DIM)
            hint = t("Nilai untuk semua stat, mis. 99 atau 108", "Value for every stat, e.g. 99 or 108")
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(C_FIELD, 12, C_FIELD_STROKE, 1)
        }
        currentCard.addView(allIn, lp(top = 12))
        currentCard.addView(
            button(
                t("⚡  Set semua stat semua pemain skuad", "⚡  Set every stat of every squad player"),
                C_FIELD, C_OK, C_FIELD_STROKE
            ) {
                val v = allIn.text.toString().trim().toIntOrNull()
                when {
                    !hasSave -> Toast.makeText(this, t("Import save dulu", "Import a save first"), Toast.LENGTH_SHORT).show()
                    v == null || v !in 1..STAT_MAX ->
                        Toast.makeText(this, t("Isi nilai 1–$STAT_MAX", "Enter a value 1–$STAT_MAX"), Toast.LENGTH_SHORT).show()
                    else -> {
                        squadPlayers.forEach { p -> setAllStats(p, v) }
                        refreshStats()
                        Toast.makeText(this, t("Masuk antrian. Tekan Export untuk menyimpan.", "Queued. Press Export to save."), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            lp(top = 8)
        )
        currentCard.addView(
            button(t("↩  Batalkan semua edit stat", "↩  Discard all stat edits"), C_FIELD, C_MUTED, C_FIELD_STROKE) {
                statEdits.clear()
                refreshStats()
            },
            lp(top = 8)
        )
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        statsBox = box
        currentCard.addView(box, lp(top = 10))
        refreshStats()
    }

    private fun setAllStats(p: SquadP, v: Int) {
        val ed = HashMap<Int, Int>()
        ALL_STAT_SLOTS.forEach { idx ->
            if (idx < p.params.size && p.params[idx] != v) ed[idx] = v
        }
        if (ed.isEmpty()) statEdits.remove(p.card) else statEdits[p.card] = ed
    }

    private fun refreshStats() {
        val box = statsBox ?: return
        box.removeAllViews()
        if (!hasSave) {
            box.addView(tv(t("Import save untuk melihat pemain skuad.", "Import a save to see your squad."), 12f, C_MUTED_DIM), lp(top = 4))
            return
        }
        if (squadPlayers.isEmpty()) {
            box.addView(tv(t("Tidak ada data pemain di save ini.", "No player data in this save."), 12f, C_MUTED_DIM), lp(top = 4))
            return
        }
        squadPlayers.sortedByDescending { it.ovr }.forEach { p ->
            val edited = statEdits.containsKey(p.card)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = RippleDrawable(
                    ColorStateList.valueOf(0x22FFFFFF),
                    shape(C_FIELD, 12, if (edited) C_OK else C_FIELD_STROKE, 1),
                    null
                )
                setOnClickListener { showStatDialog(p) }
            }
            val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            text.addView(tv(p.name, 14f, C_TEXT, "sans-serif-medium"), lp())
            text.addView(
                tv("${p.pos.ifBlank { "?" }} • OVR ${p.ovr}" + if (edited) "  •  " + t("diedit", "edited") else "", 11f, if (edited) C_OK else C_MUTED),
                lp(top = 2)
            )
            row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(tv("›", 20f, C_MUTED_DIM))
            box.addView(row, lp(top = 6))
        }
    }

    private fun showStatDialog(p: SquadP) {
        val edits = statEdits[p.card]
        val inputs = HashMap<Int, EditText>()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(6))
        }
        val allIn = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            hint = t("Isi semua dengan…", "Fill all with…")
        }
        val fillBtn = Button(this).apply {
            text = t("Isi semua", "Fill all")
            setOnClickListener {
                val v = allIn.text.toString().trim().toIntOrNull()
                if (v == null || v !in 1..STAT_MAX) {
                    Toast.makeText(this@MainActivity, t("Isi nilai 1–$STAT_MAX", "Enter a value 1–$STAT_MAX"), Toast.LENGTH_SHORT).show()
                } else {
                    inputs.values.forEach { it.setText(v.toString()) }
                }
            }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(allIn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(fillBtn)
        root.addView(top)
        STAT_GROUPS.forEach { (idTitle, enTitle, slots) ->
            root.addView(tv(t(idTitle, enTitle).uppercase(), 11f, C_OK, "sans-serif-medium"), lp(top = 14, bottom = 2))
            slots.forEach { sl ->
                if (sl.idx >= p.params.size) return@forEach
                val line = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                line.addView(
                    tv("${t(sl.id, sl.en)}  (#${sl.idx})", 13f, C_TEXT),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                val e = EditText(this).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER
                    setSingleLine(true)
                    gravity = Gravity.CENTER
                    setText((edits?.get(sl.idx) ?: p.params[sl.idx]).toString())
                }
                inputs[sl.idx] = e
                line.addView(e, LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT))
                root.addView(line)
            }
        }
        val scroll = ScrollView(this).apply { addView(root) }
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("${p.name}  •  ${p.pos.ifBlank { "?" }} ${p.ovr}")
            .setView(scroll)
            .setPositiveButton(t("Simpan", "Save")) { _, _ ->
                val ed = HashMap<Int, Int>()
                var bad = false
                inputs.forEach { (idx, e) ->
                    val v = e.text.toString().trim().toIntOrNull()
                    if (v == null || v !in 1..STAT_MAX) bad = true
                    else if (v != p.params[idx]) ed[idx] = v
                }
                if (bad) {
                    Toast.makeText(this, t("Semua nilai harus 1–$STAT_MAX", "All values must be 1–$STAT_MAX"), Toast.LENGTH_LONG).show()
                } else {
                    if (ed.isEmpty()) statEdits.remove(p.card) else statEdits[p.card] = ed
                    refreshStats()
                    Toast.makeText(this, t("Masuk antrian. Tekan Export untuk menyimpan.", "Queued. Press Export to save."), Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton(t("Reset", "Reset")) { _, _ ->
                statEdits.remove(p.card)
                refreshStats()
            }
            .setNegativeButton(t("Batal", "Cancel"), null)
            .show()
    }

    private fun applyStatEdits(root: JSONObject): Int {
        if (statEdits.isEmpty()) return 0
        val rows = root.getJSONObject("tables").getJSONObject("gameplayers").getJSONArray("rows")
        var n = 0
        for (i in 0 until rows.length()) {
            val r = rows.getJSONArray(i)
            val ed = statEdits[r.getLong(0)] ?: continue
            val j = JSONObject(r.getString(2))
            val pa = j.optJSONArray("parameters") ?: continue
            for ((slot, v) in ed) if (slot < pa.length()) pa.put(slot, v)
            r.put(2, j.toString())
            n++
        }
        return n
    }

    private fun buildAddCard() {
        addSection(t("➕  TAMBAH PEMAIN", "➕  ADD PLAYER"), C_ORANGE)
        currentCard.addView(
            tv(
                t(
                    "Cari pemain (nama, ID pemain, atau ID kartu) dari database save, lalu tambahkan ke skuad tanpa transfer di game.",
                    "Search the save's player database (name, player ID or card ID) and add players to your squad without an in-game transfer."
                ),
                12f, C_MUTED_DIM
            ),
            lp(top = 4)
        )
        val input = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(C_TEXT)
            setHintTextColor(C_MUTED_DIM)
            hint = t("Cari nama atau ID pemain (min. 2 karakter)", "Search player name or ID (min. 2 characters)")
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(C_FIELD, 12, C_FIELD_STROKE, 1)
            setText(searchText)
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) shape(C_FIELD, 12, C_ACCENT, 2)
                else shape(C_FIELD, 12, C_FIELD_STROKE, 1)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    searchText = s?.toString() ?: ""
                    resultLimit = 20
                    refreshResults()
                }
            })
        }
        searchInput = input
        currentCard.addView(input, lp(top = 12))

        val res = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        resultsBox = res
        currentCard.addView(res, lp(top = 4))

        currentCard.addView(
            tv(t("ANTRIAN (ditambahkan saat export)", "QUEUE (added on export)"), 11f, C_MUTED, "sans-serif-medium"),
            lp(top = 16)
        )
        val q = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        queueBox = q
        currentCard.addView(q, lp(top = 4))
    }

    private fun refreshResults() {
        val box = resultsBox ?: return
        box.removeAllViews()
        fun note(msg: String) = box.addView(tv(msg, 12f, C_MUTED_DIM), lp(top = 8))
        if (!hasSave) {
            note(t("Import save dulu untuk mencari pemain.", "Import a save first to search players."))
            return
        }
        val idx = playerIndex
        if (idx == null) {
            note(t("Memuat database pemain…", "Loading player database…"))
            return
        }
        val q = norm(searchText.trim())
        if (q.length < 2) {
            note(
                t(
                    "Ketik minimal 2 karakter: nama, ID pemain, atau ID kartu. Database: ${idx.size} pemain.",
                    "Type at least 2 characters: a name, player ID or card ID. Database: ${idx.size} players."
                )
            )
            return
        }
        val queued = pending.map { it.rec.card }.filter { it != 0L }.toSet()
        val numeric = q.all { it.isDigit() }
        val found = idx.filter { r ->
            r.card !in queued && if (numeric) {
                r.pid.startsWith(q) || (q.length >= 4 && r.card.toString().contains(q))
            } else {
                r.norm.contains(q)
            }
        }
            .sortedWith(
                compareByDescending<PRec> { numeric && (it.pid == q || it.card.toString() == q) }
                    .thenByDescending { it.ovr }
                    .thenBy { it.name }
            )
        if (found.isEmpty()) {
            note(t("Tidak ada pemain yang cocok.", "No matching players."))
            return
        }
        note(t("${found.size} pemain ditemukan", "${found.size} players found"))
        found.take(resultLimit).forEach { box.addView(resultRow(it), lp(top = 8)) }
        if (found.size > resultLimit) {
            val left = found.size - resultLimit
            box.addView(
                button(
                    t("Tampilkan lebih banyak (sisa $left)", "Show more ($left left)"),
                    C_FIELD, C_ACCENT, C_FIELD_STROKE
                ) {
                    resultLimit += 20
                    refreshResults()
                },
                lp(top = 10)
            )
        }
    }

    // Card palette by overall rating: top, bottom, accent (text/stripe).
    private fun cardPalette(ovr: Int): IntArray = when {
        ovr >= 95 -> intArrayOf(0xFF8B5CF6.toInt(), 0xFF1E1B4B.toInt(), 0xFFF3E8FF.toInt())
        ovr >= 90 -> intArrayOf(0xFF2A2A2E.toInt(), 0xFF0B0B0D.toInt(), 0xFFFFD66B.toInt())
        ovr >= 85 -> intArrayOf(0xFFF2C14E.toInt(), 0xFF8A5A00.toInt(), 0xFF2B1B00.toInt())
        ovr >= 80 -> intArrayOf(0xFFD7DCE5.toInt(), 0xFF6B7384.toInt(), 0xFF171B24.toInt())
        else -> intArrayOf(0xFFD08A52.toInt(), 0xFF6A3C1C.toInt(), 0xFF2A1608.toInt())
    }

    // A player card drawn by the app itself from the save data (no images needed).
    private fun playerCard(r: PRec, widthDp: Int, heightDp: Int, scale: Float = 1f): View {
        val pal = cardPalette(r.ovr)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp((8 * scale).toInt()), dp(4), dp(6))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(pal[0], pal[1])).apply {
                cornerRadius = dp((10 * scale).toInt()).toFloat()
                setStroke(dp(1), pal[2])
            }
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))
        }
        card.addView(
            tv(if (r.ovr > 0) r.ovr.toString() else "–", 26f * scale, pal[2], "sans-serif-black").apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        card.addView(
            tv(r.pos, 11f * scale, pal[2], "sans-serif-medium").apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        val bar = View(this).apply { setBackgroundColor(pal[2]); alpha = 0.55f }
        card.addView(bar, LinearLayout.LayoutParams(dp((26 * scale).toInt()), dp(1)).apply {
            setMargins(0, dp(4), 0, dp(4))
        })
        val surname = r.name.trim().substringAfterLast(' ').uppercase()
        card.addView(
            tv(surname, 9f * scale, pal[2], "sans-serif-medium").apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        return card
    }

    private fun resultRow(r: PRec): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(14), dp(10))
            background = RippleDrawable(
                ColorStateList.valueOf(0x22FFFFFF),
                shape(C_FIELD, 12, C_FIELD_STROKE, 1),
                null
            )
            if (r.card == 0L) {
                alpha = 0.6f
                setOnClickListener {
                    Toast.makeText(
                        this@MainActivity,
                        t(
                            "Pemain ini tidak punya ID kartu di save (biasanya pemain muda/regen), jadi belum bisa ditambahkan.",
                            "This player has no card ID in the save (usually a youth/regen player), so it cannot be added yet."
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                setOnClickListener { showAddDialog(r) }
            }
        }
        row.addView(playerCard(r, 58, 78))
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        text.addView(tv(r.name, 15f, C_TEXT, "sans-serif-medium"), lp())
        text.addView(
            tv("${r.pos} • OVR ${if (r.ovr > 0) r.ovr.toString() else "–"} • ${r.clubName} • €${money(r.value)}M", 11f, C_MUTED),
            lp(top = 2)
        )
        text.addView(
            tv(
                if (r.card == 0L) t("ID ${r.pid}  •  tanpa ID kartu (tidak bisa ditambah)", "ID ${r.pid}  •  no card ID (cannot be added)")
                else "ID ${r.pid}  •  Card ${r.card}",
                10f, C_MUTED_DIM
            ),
            lp(top = 2)
        )
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(12), 0, 0, 0)
        })
        return row
    }

    private fun showAddDialog(r: PRec) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
        }
        val shirtIn = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            hint = t("Slot skuad 1–$SQUAD_MAX (kosong = otomatis)", "Squad slot 1–$SQUAD_MAX (empty = auto)")
        }
        val paid = CheckBox(this).apply {
            text = t("Bayar €${money(r.value)}M dari budget transfer", "Pay €${money(r.value)}M from the transfer budget")
        }
        val big = playerCard(r, 96, 132, 1.6f)
        box.addView(big, LinearLayout.LayoutParams(dp(96), dp(132)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setMargins(0, dp(6), 0, dp(10))
        })
        box.addView(
            tv("${r.clubName}  •  ID ${r.pid}", 11f, C_MUTED).apply { gravity = Gravity.CENTER },
            lp(bottom = 8)
        )
        val variantIn = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            hint = t("ID kartu varian, mis. Big Time (opsional)", "Variant card ID, e.g. Big Time (optional)")
        }
        box.addView(
            tv(
                t(
                    "Skuad: ${squadState?.size ?: 0}/$SQUAD_MAX. Kalau sudah penuh, pemain tetap jadi milik lu tapi masuk di luar skuad (tukar lewat Kelola Skuad).",
                    "Squad: ${squadState?.size ?: 0}/$SQUAD_MAX. If it is full, the player is still yours but goes outside the squad (swap via Manage Squad)."
                ),
                10f, C_MUTED_DIM
            ),
            lp(bottom = 6)
        )
        box.addView(variantIn)
        box.addView(
            tv(
                t(
                    "Isi hanya jika pemain ini punya kartu varian lain. ID harus ada di game, kalau tidak game bisa error.",
                    "Fill only if this player has another card version. The ID must exist in the game, otherwise the game may error."
                ),
                10f, C_MUTED_DIM
            ),
            lp(top = 4)
        )
        box.addView(paid)
        android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("${r.name}  •  ${r.pos} ${r.ovr}")
            .setView(box)
            .setPositiveButton(t("Tambah", "Add")) { _, _ ->
                val shirt = shirtIn.text.toString().trim().toIntOrNull() ?: 0
                val vText = variantIn.text.toString().trim()
                val variant = vText.toLongOrNull() ?: 0L
                when {
                    vText.isNotEmpty() && (variant < 100000L || variant == r.card) ->
                        Toast.makeText(this, t("ID kartu varian tidak valid", "Invalid variant card ID"), Toast.LENGTH_SHORT).show()
                    shirtIn.text.isNotBlank() && shirt !in 1..SQUAD_MAX ->
                        Toast.makeText(this, t("Slot harus 1–$SQUAD_MAX", "Slot must be 1–$SQUAD_MAX"), Toast.LENGTH_SHORT).show()
                    shirt > 0 && pending.any { it.shirt == shirt } ->
                        Toast.makeText(this, t("Nomor itu sudah dipakai di antrian", "That number is already used in the queue"), Toast.LENGTH_SHORT).show()
                    pending.any { it.rec.card == r.card } ->
                        Toast.makeText(this, t("Pemain sudah ada di antrian", "Player is already queued"), Toast.LENGTH_SHORT).show()
                    else -> {
                        pending.add(Pending(r, shirt, if (paid.isChecked) r.value else 0.0, variant))
                        refreshQueue()
                        refreshResults()
                        Toast.makeText(this, t("Masuk antrian. Tekan Export untuk menyimpan.", "Queued. Press Export to save."), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(t("Batal", "Cancel"), null)
            .show()
    }

    private fun refreshQueue() {
        val box = queueBox ?: return
        box.removeAllViews()
        if (pending.isEmpty()) {
            box.addView(tv(t("Belum ada pemain di antrian.", "No players queued."), 12f, C_MUTED_DIM), lp(top = 4))
            return
        }
        pending.forEachIndexed { i, p -> box.addView(queueRow(i, p), lp(top = 6)) }
    }

    private fun queueRow(i: Int, p: Pending): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(8), dp(8))
            background = shape(C_FIELD, 12, C_ACCENT, 1)
        }
        val feeStr = if (p.fee > 0) "€${money(p.fee)}M" else t("Gratis", "Free")
        val shirtStr = if (p.shirt > 0) "#${p.shirt}" else t("nomor otomatis", "auto number")
        row.addView(playerCard(p.rec, 44, 60, 0.75f), LinearLayout.LayoutParams(dp(44), dp(60)).apply {
            setMargins(0, 0, dp(12), 0)
        })
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        text.addView(tv(p.rec.name, 14f, C_TEXT, "sans-serif-medium"), lp())
        text.addView(tv("$shirtStr • $feeStr", 11f, C_MUTED), lp(top = 2))
        if (p.variant > 0) text.addView(tv(t("Kartu varian ${p.variant}", "Variant card ${p.variant}"), 10f, C_MUTED_DIM), lp(top = 2))
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val x = tv("✕", 18f, C_ERR).apply {
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener {
                pending.removeAt(i)
                refreshQueue()
                refreshResults()
            }
        }
        row.addView(x)
        return row
    }

    private fun addInfo(): String {
        val statLine = if (statEdits.isEmpty()) "" else "\n\n" + t(
            "Statistik diedit: ${statEdits.size} pemain",
            "Stats edited: ${statEdits.size} players"
        )
        if (pending.isEmpty()) return statLine
        val sb = StringBuilder("\n\n" + t("Pemain baru:", "New players:"))
        pending.forEach {
            val shirtStr = if (it.shirt > 0) "#${it.shirt}" else "auto"
            val feeStr = if (it.fee > 0) "€${money(it.fee)}M" else t("gratis", "free")
            val vStr = if (it.variant > 0) " • card ${it.variant}" else ""
            sb.append("\n• ${it.rec.name} ($shirtStr) • $feeStr$vStr")
        }
        val fees = pending.sumOf { it.fee }
        if (fees > 0) {
            sb.append("\n" + t("Total €${money(fees)}M dipotong dari budget transfer.", "Total €${money(fees)}M is taken from the transfer budget."))
        }
        return sb.toString() + statLine
    }

    // Writes the queued players into the save: a cloned game-player row, a squad slot,
    // the world database record and the market log (same places a normal transfer writes).
    private fun applyAdds(root: JSONObject, adds: List<Pending>, ledgerArr: JSONArray): Int {
        val summary = root.getJSONObject("summary")
        val date = summary.optString("date")
        val season = summary.optInt("season", 1)
        val round = summary.optInt("round", 0)
        val team = teamId.toInt()
        val meta = root.getJSONObject("meta")
        val tables = root.getJSONObject("tables")
        val gpTable = tables.getJSONObject("gameplayers")
        val cols = gpTable.getJSONArray("cols")
        require(cols.length() >= 5 && cols.getString(0) == "id" && cols.getString(1) == "serial" && cols.getString(2) == "json") {
            t("Format tabel pemain tidak dikenali.", "Unrecognized player table format.")
        }
        val rows = gpTable.getJSONArray("rows")
        val squadRow = tables.getJSONObject("squads").getJSONArray("rows").getJSONArray(0)
        val squad = JSONObject(squadRow.getString(1))
        val plist = squad.getJSONObject("squad_data").getJSONArray("player_list")

        val owned = HashSet<Long>()
        var maxSerial = 0L
        for (i in 0 until rows.length()) {
            val r = rows.getJSONArray(i)
            owned.add(r.getLong(0))
            maxSerial = max(maxSerial, r.getLong(1))
        }
        val used = HashSet<Int>()
        for (i in 0 until plist.length()) used.add(plist.getJSONObject(i).optInt("uniform_number", 0))

        val worldObj = world
        val v1 = if (worldKey == "iml_world_v1" && worldObj != null) worldObj
        else JSONObject(meta.optString("iml_world_v1").ifBlank { "{\"players\":{},\"clubs\":{}}" })
        val v1p = v1.optJSONObject("players") ?: JSONObject().also { v1.put("players", it) }
        val v1c = v1.optJSONObject("clubs")

        // Owned players that can be cloned as a template.
        val worldByCard = HashMap<Long, JSONObject>()
        val wk = v1p.keys()
        while (wk.hasNext()) {
            val rec = v1p.optJSONObject(wk.next()) ?: continue
            val c = rec.optLong("card", 0L)
            if (c != 0L) worldByCard[c] = rec
        }
        class Tmpl(val json: String, val w: JSONObject?, val overall: Int)
        val tmpls = ArrayList<Tmpl>()
        val natMap = HashMap<String, Int>()
        for (i in 0 until rows.length()) {
            val r = rows.getJSONArray(i)
            val js = r.getString(2)
            val pj = JSONObject(js)
            val w = worldByCard[r.getLong(0)]
            tmpls.add(Tmpl(js, w, pj.optInt("_overall", 0)))
            val nat = w?.optString("nat", "") ?: ""
            if (nat.isNotBlank() && pj.has("_nation_id")) natMap[nat] = pj.optInt("_nation_id")
        }
        require(tmpls.isNotEmpty()) { t("Tidak ada pemain acuan di skuad.", "No reference player in the squad.") }

        val fileObjs = LinkedHashMap<String, JSONObject>()
        val mk = JSONObject(meta.optString("iml_market_v1").ifBlank { "{}" })
        val signed = mk.optJSONArray("signed") ?: JSONArray().also { mk.put("signed", it) }
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(java.util.Date()) + "+00:00"
        var added = 0

        for (a in adds) {
            val fileObj = fileObjs.getOrPut(a.rec.file) {
                if (a.rec.file == "iml_world_v1") v1
                else if (a.rec.file == worldKey && worldObj != null) worldObj
                else JSONObject(meta.getString(a.rec.file))
            }
            val players = fileObj.optJSONObject("players") ?: continue
            val rec = players.optJSONObject(a.rec.pid) ?: continue
            val baseCard = rec.optLong("card", 0L)
            val card = if (a.variant > 0L) a.variant else baseCard
            if (baseCard == 0L || card == 0L || owned.contains(card) || owned.contains(baseCard)) continue
            // The game accepts at most SQUAD_MAX players in the squad list; extra players are owned but kept outside it.
            val shirt = if (plist.length() >= SQUAD_MAX) 0 else plist.length() + 1
            val serial = ++maxSerial

            // Template: same position, then same group, then highest overall.
            val tm = tmpls.maxByOrNull { tpl ->
                val w = tpl.w
                val pm = when {
                    w != null && w.optString("pos") == rec.optString("pos") -> 2
                    w != null && w.optString("grp") == rec.optString("grp") -> 1
                    else -> 0
                }
                pm * 1000 + tpl.overall
            }!!
            val nj = JSONObject(tm.json)
            nj.put("gameplayer_id", JSONObject().put("id", card).put("serial", serial))
            nj.put("uniform_number", shirt)
            val ovr = rec.optInt("ovr", 0)
            if (ovr > 0) nj.put("_overall", ovr)
            if (a.rec.file.startsWith("iml_world_lg_")) {
                a.rec.file.removePrefix("iml_world_lg_").toIntOrNull()?.let { nj.put("_league_id", it) }
            }
            natMap[rec.optString("nat", "")]?.let { nj.put("_nation_id", it) }
            nj.put("initial_base_team_id", 0)
            for (k in listOf("games", "goal", "assist", "red_card")) nj.put(k, 0)
            val ca = nj.optJSONObject("_iml_ca") ?: JSONObject()
            if (rec.optInt("ca", 0) > 0) ca.put("ca", rec.optInt("ca"))
            if (rec.optInt("pa", 0) > 0) ca.put("pa", rec.optInt("pa"))
            nj.put("_iml_ca", ca)
            val until = rec.optInt("until", 3).let { if (it <= 0) 3 else it }
            nj.put("_iml_contract", JSONObject().put("wage", rec.optInt("wage", 0)).put("until", until))
            nj.put("_iml_perm", JSONObject())

            rows.put(JSONArray().put(card).put(serial).put(nj.toString()).put("match_stats").put(nowIso))
            if (shirt > 0) {
                plist.put(
                    JSONObject()
                        .put("gameplayer_id", JSONObject().put("id", card).put("serial", serial))
                        .put("uniform_number", shirt)
                )
            }

            // Move the world record to the user's club.
            val fromClub = rec.optInt("club", 0)
            val moved = JSONObject(rec.toString())
            moved.put("club", team)
            if (a.variant > 0L) moved.put("card", card)
            moved.put("src", "t")
            moved.put("shirt", shirt)
            moved.put("moved", date)
            if (a.rec.file != "iml_world_v1") players.remove(a.rec.pid)
            v1p.put(a.rec.pid, moved)
            fileObj.optJSONObject("clubs")?.optJSONObject(fromClub.toString())?.let {
                it.put("n", max(0, it.optInt("n", 0) - 1))
            }
            v1c?.optJSONObject(teamId)?.let { it.put("n", it.optInt("n", 0) + 1) }
            club?.let { it.put("n", it.optInt("n", 0) + 1) }

            signed.put(
                JSONObject().put("card", card).put("team", fromClub).put("name", rec.optString("name", ""))
                    .put("fee", a.fee).put("season", season).put("fixture", round).put("free", a.fee <= 0.0)
            )
            if (a.fee > 0.0) {
                ledgerArr.put(
                    JSONObject().put("season", season).put("fixture", round).put("kind", "transfer-in")
                        .put("amount", -a.fee).put("note", "签下 " + rec.optString("name", ""))
                        .put("card", card).put("date", date)
                )
            }
            owned.add(card)
            if (shirt > 0) used.add(shirt)
            added++
        }

        if (added > 0) {
            for ((k, obj) in fileObjs) if (k != "iml_world_v1") meta.put(k, obj.toString())
            meta.put("iml_world_v1", v1.toString())
            meta.put("iml_market_v1", mk.toString())
            squadRow.put(1, squad.toString())
        }
        return added
    }

    // ---------- Animations ----------
    private fun animationsOn(): Boolean {
        if (!(cfg?.optBoolean("animations", true) ?: true)) return false
        // Respect the system "remove animations" accessibility setting.
        return try {
            android.provider.Settings.Global.getFloat(
                contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) != 0f
        } catch (e: Exception) {
            true
        }
    }

    private fun bannerScroll(): Boolean = cfg?.optBoolean("banner_scroll", true) ?: true

    // Running-text banner: slides from the right edge to the left edge, then repeats.
    private fun makeTicker(text: String): View {
        val frame = FrameLayout(this)
        val label = TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(C_ACCENT)
            setSingleLine(true)
        }
        label.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val textWidth = label.measuredWidth
        frame.addView(label, FrameLayout.LayoutParams(textWidth, ViewGroup.LayoutParams.WRAP_CONTENT))

        fun start(tries: Int) {
            if (!frame.isAttachedToWindow) return
            val w = frame.width
            if (w <= 0) {
                if (tries < 20) frame.postDelayed({ start(tries + 1) }, 100)
                return
            }
            val distance = (w + textWidth).toFloat()
            val anim = ValueAnimator.ofFloat(w.toFloat(), -textWidth.toFloat()).apply {
                duration = (distance / dp(55) * 1000f).toLong().coerceAtLeast(4000L)
                interpolator = LinearInterpolator()
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener { label.translationX = it.animatedValue as Float }
            }
            anims.add(anim)
            anim.start()
        }
        frame.post { start(0) }
        return frame
    }

    // Cards fade in and slide up one after another when the app opens.
    private fun animateEntrance() {
        val n = container.childCount
        for (i in 0 until n) {
            val v = container.getChildAt(i)
            v.alpha = 0f
            v.translationY = dp(18).toFloat()
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(minOf(i, 9) * 70L)
                .setDuration(380)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    // Gentle heartbeat on the header logo.
    private fun startPulse(view: View) {
        val a = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.07f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.07f)
        ).apply {
            duration = 1300
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        anims.add(a)
        a.start()
    }

    private fun showCoachCard(): Boolean = cfg?.optBoolean("show_coach", true) ?: true

    private fun cmpVersion(a: String, b: String): Int {
        val x = a.removePrefix("v").split(".").map { it.trim().toIntOrNull() ?: 0 }
        val y = b.removePrefix("v").split(".").map { it.trim().toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    private fun outdated(): Boolean {
        val min = cfg?.optString("min_version", "") ?: ""
        return min.isNotBlank() && cmpVersion(APP_VERSION, min) < 0
    }

    private fun updateUrl(): String {
        val u = cfg?.optString("update_url", "") ?: ""
        return if (u.startsWith("https://")) u else ""
    }

    private fun updateMessage(): String = cfgText("update_message").ifBlank {
        t("Versi baru aplikasi sudah tersedia. Silakan update.", "A new version of the app is available. Please update.")
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show()
        }
    }

    private fun checkUpdateDialog() {
        if (!outdated() || updateDialogShown) return
        updateDialogShown = true
        val url = updateUrl()
        val b = android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(t("Update diperlukan", "Update required"))
            .setMessage(updateMessage())
            .setNegativeButton(t("Nanti", "Later"), null)
        if (url.isNotEmpty()) b.setPositiveButton("Download") { _, _ -> openUrl(url) }
        b.show()
    }

    private fun httpGet(url: String, maxBytes: Int): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            conn = c
            c.connectTimeout = 6000
            c.readTimeout = 8000
            c.requestMethod = "GET"
            c.setRequestProperty("Cache-Control", "no-cache")
            if (c.responseCode != 200) return null
            val out = ByteArrayOutputStream()
            c.inputStream.use { ins ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return null
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun logoFile() = File(filesDir, "remote_logo.png")

    private fun saveLogo(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return false
        return try {
            logoFile().outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun fetchConfig() {
        Thread {
            try {
                // The minute-based suffix keeps GitHub's CDN cache from serving a stale file for long.
                val raw = httpGet(CONFIG_URL + "?t=" + (System.currentTimeMillis() / 60000), 65536)
                    ?: return@Thread
                val text = String(raw, Charsets.UTF_8)
                val json = JSONObject(text) // throws if the file is not valid JSON, so a typo never breaks the app
                val p = prefs()
                var changed = text != p.getString("cfg", null)

                val logoUrl = json.optString("logo_url", "")
                val cachedLogoUrl = p.getString("logo_url", "") ?: ""
                if (logoUrl != cachedLogoUrl) {
                    if (logoUrl.startsWith("https://")) {
                        val bytes = httpGet(logoUrl, 3_000_000)
                        if (bytes != null && saveLogo(bytes)) {
                            p.edit().putString("logo_url", logoUrl).apply()
                            changed = true
                        }
                    } else {
                        logoFile().delete()
                        p.edit().putString("logo_url", "").apply()
                        changed = true
                    }
                }
                if (changed) p.edit().putString("cfg", text).apply()

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (changed) {
                        applyConfig(json)
                        rebuildUi()
                    }
                    checkUpdateDialog()
                }
            } catch (e: Exception) {
                // Offline or bad config: keep using what we already have.
            }
        }.start()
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
    // Order: logo downloaded from the server, then res/drawable/logo.* from the build, then a built-in monogram.
    private fun makeLogo(sizeDp: Int): View {
        val params = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
            setMargins(0, 0, dp(14), 0)
        }
        val f = logoFile()
        if (f.exists()) {
            val bmp = BitmapFactory.decodeFile(f.path)
            if (bmp != null) {
                return ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = shape(C_FIELD, 16)
                    clipToOutline = true
                    outlineProvider = ViewOutlineProvider.BACKGROUND
                    layoutParams = params
                }
            }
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
                intArrayOf(mix(WHITE, C_ACCENT, 0.35f), mix(BLACK, C_ACCENT, 0.15f))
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
    private fun changelogText(): String {
        // The server can replace the changelog; otherwise use the built-in one.
        val arr = cfg?.optJSONArray("changelog")
        if (arr != null && arr.length() > 0) {
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val body = o.optString(lang, o.optString("en", ""))
                if (sb.isNotEmpty()) sb.append("\n\n")
                sb.append(o.optString("version", "")).append("\n").append(body)
            }
            if (sb.isNotEmpty()) return sb.toString()
        }
        return listOf(
            "v1.9.1  •  ${t("terbaru", "latest")}" to t(
                "• Kelola Skuad: susunan pemain inti dan cadangan sekarang ikut terjaga saat menukar, mengeluarkan, atau merapikan skuad (sebelumnya formasi bisa kosong)\n• Slot skuad pemain baru dipilih otomatis",
                "• Manage Squad: the starting XI and bench are now preserved when swapping, removing or trimming the squad (the lineup could end up empty before)\n• The squad slot of a new player is chosen automatically"
            ),
            "v1.9" to t(
                "• Kelola Skuad: game hanya menerima $SQUAD_MAX pemain di skuad. Tukar pemain skuad dengan pemain di luar skuad, keluarkan, atau Rapikan ke $SQUAD_MAX\n• Tambah Pemain otomatis menaruh pemain di luar skuad kalau skuad sudah penuh\n• Export diblokir kalau skuad lebih dari $SQUAD_MAX (penyebab error masuk match)",
                "• Manage Squad: the game accepts only $SQUAD_MAX players in the squad. Swap squad players with ones outside, remove, or Trim to $SQUAD_MAX\n• Add Player puts players outside the squad automatically when it is full\n• Export is blocked if the squad has more than $SQUAD_MAX (the cause of the match-start error)"
            ),
            "v1.8" to t(
                "• Statistik pemain: edit atribut pemain skuad satu per satu atau set semua sekaligus (nilai di atas 99 juga bisa)",
                "• Player stats: edit the attributes of your squad players one by one or set them all at once (values above 99 allowed)"
            ),
            "v1.7.3" to t(
                "• Bisa membuka save dari perangkat lain: data finance/klub yang hilang tidak lagi menggagalkan import\n• Pesan error sekarang menyebut apa yang kurang di save",
                "• Saves from other devices can be opened: missing finance/club data no longer blocks the import\n• The error message now says what is missing in the save"
            ),
            "v1.7.2" to t(
                "• Tambah Pemain: bisa pakai ID kartu varian (mis. Big Time) untuk pemain yang dipilih",
                "• Add Player: you can use a variant card ID (e.g. Big Time) for the selected player"
            ),
            "v1.7.1" to t(
                "• Tambah Pemain: semua pemain di database save sekarang muncul di daftar, termasuk yang belum punya ID kartu (ditandai, belum bisa ditambah)\n• Hasil pencarian tidak dibatasi 20 lagi: ada tombol Tampilkan lebih banyak dan jumlah hasil",
                "• Add Player: every player in the save's database now appears in the list, including those without a card ID (marked, cannot be added yet)\n• Search results are no longer capped at 20: a Show more button and a result count were added"
            ),
            "v1.6.1" to t(
                "• Tambah Pemain: tiap pemain tampil dengan kartu buatan app (warna sesuai OVR)\n• Kartu besar di dialog tambah pemain dan kartu kecil di antrian",
                "• Add Player: each player shows an app-drawn card (color by OVR)\n• Large card in the add dialog and a small one in the queue"
            ),
            "v1.6" to t(
                "• Editor pelatih: nama manager bisa diganti",
                "• Coach editor: the manager name can be changed"
            ),
            "v1.5.1" to t(
                "• Tambah Pemain: bisa cari pakai ID pemain atau ID kartu, selain nama\n• ID pemain dan ID kartu ditampilkan di hasil pencarian",
                "• Add Player: search by player ID or card ID as well as by name\n• Player ID and card ID are shown in the search results"
            ),
            "v1.5" to t(
                "• Tambah Pemain: cari pemain mana pun dari database save dan masukkan ke skuad tanpa transfer di game\n• Pilihan gratis atau bayar harga pasar dari budget transfer\n• Nomor jersey bisa dipilih atau otomatis\n• Antrian pemain, diterapkan saat Export",
                "• Add Player: search any player in the save's database and add them to your squad without an in-game transfer\n• Free, or pay the market price from the transfer budget\n• Pick a shirt number or let it be automatic\n• Player queue, applied on Export"
            ),
            "v1.4" to t(
                "• Animasi: tampilan muncul bertahap, logo berdenyut halus\n• Pengumuman bisa berupa teks berjalan\n• Animasi bisa dimatikan dari server (dan otomatis mati jika animasi sistem dimatikan)",
                "• Animations: staggered entrance and a gently pulsing logo\n• Announcements can be a scrolling ticker\n• Animations can be switched off from the server (and are off when system animations are off)"
            ),
            "v1.3" to t(
                "• Aplikasi sekarang online: tampilan bisa diperbarui dari server\n• Banner pengumuman dan pesan update\n• Logo dan tema warna bisa diganti dari server\n• Pengaturan tersimpan, tetap jalan saat offline",
                "• The app is now online: its look can be updated from the server\n• Announcement banner and update notice\n• Logo and color theme can be changed from the server\n• Settings are cached, so it still works offline"
            ),
            "v1.2" to t(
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
    }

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
        coachHint = null
        searchInput = null
        resultsBox = null
        queueBox = null
        statsBox = null
        squadBox = null
        anims.forEach { it.cancel() }
        anims.clear()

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
                intArrayOf(C_HEAD1, C_HEAD2)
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
            chip("V$APP_VERSION  •  ONLINE", C_ACCENT_DIM, C_ACCENT),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topRow.addView(langToggle())
        header.addView(topRow, lp())

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.clipChildren = false
        val logoView = makeLogo(64)
        brandRow.addView(logoView)
        if (animationsOn()) startPulse(logoView)
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleText = cfg?.optString("title", "")?.takeIf { it.isNotBlank() } ?: "RXNYZ SAVE EDITOR"
        val subtitleText = cfgText("subtitle").ifBlank {
            t("Editor save untuk eFootball Liga Utama 73", "Save editor for eFootball Liga Utama 73")
        }
        brandText.addView(tv(titleText, 21f, C_TEXT, "sans-serif-black"), lp())
        brandText.addView(tv(subtitleText, 12f, C_MUTED), lp(top = 4))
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

        // Update notice (only a message: the app keeps working)
        if (outdated()) {
            val url = updateUrl()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = shape(C_ERR_DIM, 16, C_ERR, 1)
            }
            card.addView(
                tv("⬆️  " + t("Versi baru diperlukan", "New version required"), 14f, C_ERR, "sans-serif-medium"),
                lp()
            )
            card.addView(tv(updateMessage(), 12f, C_TEXT), lp(top = 6))
            if (url.isNotEmpty()) {
                card.addView(
                    button("⬇  Download", C_ERR, 0xFF2A0A0A.toInt(), 0) { openUrl(url) },
                    lp(top = 12)
                )
            }
            container.addView(card, lp(bottom = 14))
        }

        // Announcement banner from the server
        val bannerText = cfgText("banner")
        if (bannerText.isNotBlank()) {
            val banner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = shape(C_ACCENT_DIM, 16, C_ACCENT, 1)
            }
            if (animationsOn() && bannerScroll()) {
                banner.addView(makeTicker("📢  $bannerText"), lp())
            } else {
                banner.addView(tv("📢  $bannerText", 13f, C_ACCENT), lp())
            }
            container.addView(banner, lp(bottom = 14))
        }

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

        if (showCoachCard()) {
            addSection(t("👔  PELATIH", "👔  COACH"), C_PURPLE)
            val hint = tv("", 12f, C_MUTED_DIM)
            coachHint = hint
            currentCard.addView(hint, lp(top = 4))
            addTextField(t("Nama manager", "Manager name"), "coach_name")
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
        }

        if (showStatsCard()) buildStatsCard()
        if (showSquadCard()) buildSquadCard()
        if (showAddCard()) buildAddCard()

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
        note.addView(
            tv(
                t(
                    "🌐  Aplikasi mengambil pengaturan tampilan (tema, logo, pengumuman) dari server. File save kamu tidak pernah dikirim ke mana pun, semua proses edit terjadi di HP.",
                    "🌐  The app downloads its display settings (theme, logo, announcements) from a server. Your save file is never uploaded anywhere; all editing happens on your phone."
                ),
                12f, C_MUTED
            ),
            lp(top = 8)
        )
        container.addView(note, lp(bottom = 18))

        val footer = tv("RXNYZ Save Editor • v$APP_VERSION", 11f, C_MUTED_DIM)
        footer.gravity = Gravity.CENTER
        container.addView(footer, lp())

        refreshQueue()
        refreshResults()
        refreshState()

        if (!entranceDone) {
            entranceDone = true
            if (animationsOn()) animateEntrance()
        }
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

        coachHint?.text = when {
            !hasSave -> t("Import save untuk mengedit data pelatih.", "Import a save to edit the coach.")
            hasCoach -> t(
                "Atribut 0–99 • Dompet di atas 2.147.483.647 bisa tampil aneh di game, tes pakai salinan",
                "Attributes 0–99 • A wallet above 2,147,483,647 may display oddly in-game, test on a copy"
            )
            else -> t("Data pelatih tidak ditemukan di save ini.", "No coach data found in this save.")
        }

        setEditorEnabled(editorEnabled)
        setCoachEnabled(editorEnabled && hasCoach)
        if (hasSave && !finOk) FIN_KEYS.forEach {
            fields[it]?.isEnabled = false
            fields[it]?.alpha = 0.45f
        }
        searchInput?.isEnabled = editorEnabled
        searchInput?.alpha = if (editorEnabled) 1f else 0.45f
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

    private fun addTextField(caption: String, key: String) {
        currentCard.addView(tv(caption, 12f, C_MUTED, "sans-serif-medium"), lp(top = 14, bottom = 6))
        val edit = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            filters = arrayOf(android.text.InputFilter.LengthFilter(40))
            setTextColor(C_TEXT)
            setHintTextColor(C_MUTED_DIM)
            hint = t("Nama manager", "Manager name")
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

    // True when the coach card is on screen (the server can hide it).
    private fun coachUi(): Boolean = fields.containsKey("coach_wallet")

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

    // Fills empty coach fields from the loaded save (used when the coach card reappears after a config change).
    private fun fillCoachFields() {
        val co = coach ?: return
        val attrs = co.optJSONObject("attributes")
        val wallet = co.optJSONObject("wallet")
        fun fillIf(key: String, v: Double) {
            val f = fields[key] ?: return
            if (f.text.isNullOrEmpty()) put(key, v)
        }
        fields["coach_name"]?.let { if (it.text.isNullOrEmpty()) it.setText(co.optString("name", "")) }
        if (wallet != null) fillIf("coach_wallet", wallet.optDouble("balance_eur", 0.0))
        if (attrs != null) {
            fillIf("coach_coaching", attrs.optDouble("coaching", 0.0))
            fillIf("coach_negotiation", attrs.optDouble("negotiation", 0.0))
            fillIf("coach_youth", attrs.optDouble("youth", 0.0))
            fillIf("coach_management", attrs.optDouble("management", 0.0))
        }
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
            val f: JSONObject? = try {
                if (financeText.isNotBlank()) JSONObject(financeText) else null
            } catch (e: Exception) {
                null
            }
            // The club's world file is normally iml_world_lg_<comp>; other saves keep it elsewhere, so look further.
            var w: JSONObject? = null
            var c: JSONObject? = null
            var foundKey = ""
            val candidates = ArrayList<String>()
            candidates.add("iml_world_lg_$newCompId")
            candidates.add("iml_world_v1")
            meta.keys().forEach { if (it.startsWith("iml_world_lg_")) candidates.add(it) }
            for (key in candidates.distinct()) {
                val text = meta.optString(key)
                if (text.isBlank()) continue
                try {
                    val ww = JSONObject(text)
                    val cc = ww.optJSONObject("clubs")?.optJSONObject(newTeamId)
                    if (cc != null) {
                        w = ww
                        c = cc
                        foundKey = key
                        break
                    }
                } catch (e: Exception) {
                    // try the next file
                }
            }
            val hasCoachData = meta.optString("iml_coach_v1").isNotBlank()
            require(f != null || c != null || hasCoachData) {
                val have = ArrayList<String>().apply { meta.keys().forEach { add(it) } }.sorted().take(14).joinToString(", ")
                t(
                    "Save ini tidak punya data finance, klub, maupun pelatih yang dikenali. Team $newTeamId, comp $newCompId. Key meta: $have",
                    "This save has no recognizable finance, club or coach data. Team $newTeamId, comp $newCompId. Meta keys: $have"
                )
            }
            val finUsable = f != null && c != null

            teamId = newTeamId
            compId = newCompId
            worldKey = foundKey
            finOk = finUsable
            rootJson = parsed
            finance = f
            world = w
            club = c
            ledger = f?.optJSONArray("ledger") ?: JSONArray()
            teamName = c?.optString("name", "")?.takeIf { it.isNotBlank() }
                ?: summary.optString("team_name", "Unknown club")

            if (finUsable) {
                val ff = f!!
                val cc = c!!
                put("club_budget", ff.optDouble("budget", cc.optDouble("budget", 0.0)))
                put("wage_cap", cc.optDouble("wage_cap", 0.0))
                put("payroll", cc.optDouble("payroll", 0.0))
                put("wage_alloc", ff.optDouble("wage_alloc", 0.0))
                put("ops", ff.optDouble("ops", 0.0))
                put("rev_tv", sumLedger("tv"))
                put("rev_matchday", sumLedger("matchday"))
                put("rev_sponsor", sumLedger("sponsor"))
                put("rev_europe", sumLedger("europe"))
            } else {
                FIN_KEYS.forEach { fields[it]?.setText("") }
            }

            val coachText = meta.optString("iml_coach_v1")
            val co: JSONObject? = try {
                if (coachText.isNotBlank()) JSONObject(coachText) else null
            } catch (e: Exception) {
                null
            }
            coach = co
            val attrs = co?.optJSONObject("attributes")
            val wallet = co?.optJSONObject("wallet")
            if (co != null) fields["coach_name"]?.setText(co.optString("name", ""))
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
            pending.clear()
            statEdits.clear()
            loadSquadPlayers(parsed)
            loadSquadState(parsed)
            refreshStats()
            refreshSquad()
            refreshQueue()
            refreshState()
            startIndexing()
            Toast.makeText(
                this,
                if (finUsable) t("Save berhasil diimport", "Save imported")
                else t(
                    "Save diimport, tapi tanpa data finance/klub. Hanya pelatih dan Tambah Pemain yang bisa dipakai.",
                    "Save imported, but without finance/club data. Only the coach and Add Player can be used."
                ),
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            rootJson = null
            hasSave = false
            hasCoach = false
            coach = null
            statEdits.clear()
            squadPlayers = emptyList()
            squadState = null
            squadDirty = false
            refreshStats()
            refreshSquad()
            editorEnabled = false
            pending.clear()
            indexGen++
            playerIndex = null
            refreshQueue()
            refreshResults()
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
            val withCoach = coach != null && coachUi()
            val lines = (if (!finOk) emptyList() else listOf(
                "${t("Transfer budget klub", "Club transfer budget")}: €${read("club_budget")}M",
                "${t("Batas gaji mingguan", "Weekly wage cap")}: €${read("wage_cap")}K",
                "Payroll: €${read("payroll")}K",
                "${t("Alokasi gaji", "Wage allocation")}: €${read("wage_alloc")}K",
                "TV: €${read("rev_tv")}M",
                "Matchday: €${read("rev_matchday")}M",
                "Sponsor: €${read("rev_sponsor")}M",
                "${t("Bonus Eropa", "European bonus")}: €${read("rev_europe")}M",
                "${t("Operasional", "Operations")}: €${read("ops")}M"
            )) + if (withCoach) listOf(
                "${t("Dompet pelatih", "Coach wallet")}: €${read("coach_wallet")}",
                "Coaching: ${read("coach_coaching")}",
                "Negotiation: ${read("coach_negotiation")}",
                "Youth: ${read("coach_youth")}",
                "Management: ${read("coach_management")}"
            ) else emptyList<String>()
            val warn = if (withCoach && read("coach_wallet") > INT_LIMIT)
                "\n\n" + t(
                    "⚠ Dompet pelatih di atas 2.147.483.647. Tes dulu di game pakai salinan save.",
                    "⚠ Coach wallet is above 2,147,483,647. Test in-game on a copy of the save first."
                )
            else ""
            android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(t("Preview nilai yang akan disimpan", "Values that will be saved"))
                .setMessage(lines.joinToString("\n") + warn + addInfo())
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
            val f = finance
            val w = world
            val c = club
            val arr = ledger ?: JSONArray()
            val finEdit = finOk && f != null && c != null

            val budget = if (finEdit) read("club_budget") else 0.0
            val cap = if (finEdit) read("wage_cap") else 0.0
            val payrollValue = if (finEdit) read("payroll") else 0.0
            val allocation = if (finEdit) read("wage_alloc") else 0.0
            require(budget >= 0 && cap >= 0 && payrollValue >= 0 && allocation >= 0) {
                t("Nilai keuangan tidak boleh negatif.", "Finance values must not be negative.")
            }

            // Without finance data nothing can be paid for, so queued players are added for free.
            val adds = if (finEdit) pending.toList() else pending.map { Pending(it.rec, it.shirt, 0.0, it.variant) }
            val fees = adds.sumOf { it.fee }
            val budgetOut = if (fees > 0) Math.round((budget - fees) * 10.0) / 10.0 else budget
            require(budgetOut >= 0) {
                t(
                    "Budget transfer tidak cukup untuk membayar pemain baru (butuh €${money(fees)}M).",
                    "Transfer budget is not enough to pay for the new players (needs €${money(fees)}M)."
                )
            }

            // If the server hides the coach card, the coach data is left untouched.
            val co = if (coachUi()) coach else null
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
                val newName = fields["coach_name"]?.text?.toString()?.trim().orEmpty()
                require(newName.isNotEmpty()) {
                    t("Nama manager tidak boleh kosong.", "Manager name cannot be empty.")
                }
                if (newName != co.optString("name", "")) co.put("name", newName)
                putNum(wallet, "balance_eur", walletValue)
            }

            if (finEdit) {
                c!!.put("budget", budgetOut)
                f!!.put("budget", budgetOut)
                c.put("wage_cap", cap)
                c.put("payroll", payrollValue)
                f.put("wage_alloc", allocation)
                f.put("ops", read("ops"))

                setLedgerTotal(arr, "tv", read("rev_tv"))
                setLedgerTotal(arr, "matchday", read("rev_matchday"))
                setLedgerTotal(arr, "sponsor", read("rev_sponsor"))
                setLedgerTotal(arr, "europe", read("rev_europe"))
            }
            squadState?.let { st ->
                require(st.size <= SQUAD_MAX || squadDirty) {
                    t(
                        "Skuad berisi ${st.size} pemain, game hanya menerima $SQUAD_MAX. Pakai Kelola Skuad > Rapikan dulu.",
                        "The squad has ${st.size} players but the game accepts only $SQUAD_MAX. Use Manage Squad > Trim first."
                    )
                }
                require(st.size <= SQUAD_MAX) {
                    t(
                        "Skuad berisi ${st.size} pemain, game hanya menerima $SQUAD_MAX. Pakai Kelola Skuad > Rapikan dulu.",
                        "The squad has ${st.size} players but the game accepts only $SQUAD_MAX. Use Manage Squad > Trim first."
                    )
                }
            }
            applySquadState(parsed)
            if (adds.isNotEmpty()) applyAdds(parsed, adds, arr)
            val statsDone = applyStatEdits(parsed)

            val meta = parsed.getJSONObject("meta")
            if (finEdit) {
                meta.put("iml_finance_v1", f!!.toString())
                if (w != null && worldKey.isNotEmpty()) meta.put(worldKey, w.toString())
            }
            if (co != null) meta.put("iml_coach_v1", co.toString())

            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { gz ->
                gz.write(parsed.toString().toByteArray(Charsets.UTF_8))
            }
            contentResolver.openOutputStream(uri, "w")?.use { it.write(out.toByteArray()) }
                ?: error(t("Tidak dapat menulis file tujuan", "Could not write the destination file"))
            statusKey = "export_ok"
            statusArg = uri.lastPathSegment ?: ""
            if (adds.isNotEmpty()) {
                pending.clear()
                if (finEdit) put("club_budget", budgetOut)
                playerIndex = null
                startIndexing()
                refreshQueue()
            }
            if (statsDone > 0 || adds.isNotEmpty() || squadDirty) {
                statEdits.clear()
                loadSquadPlayers(parsed)
                loadSquadState(parsed)
                refreshStats()
                refreshSquad()
            }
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
