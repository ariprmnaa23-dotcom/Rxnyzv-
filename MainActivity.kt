package com.rxnyz.saveeditor

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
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
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.max

private const val APP_VERSION = "1.3"

// Remote config: edit config.json in the GitHub repo and every installed app picks it up.
private const val CONFIG_URL = "https://raw.githubusercontent.com/ariprmnaa23-dotcom/Rxnyzv-/main/config.json"

// ---------- Palette (defaults; the remote "theme" block can override these) ----------
private val D_BG = 0xFF060A12.toInt()
private val D_CARD = 0xFF0C1220.toInt()
private val D_STROKE = 0xFF1A2438.toInt()
private val D_FIELD = 0xFF080E18.toInt()
private val D_FIELD_STROKE = 0xFF1E2A40.toInt()
private val D_TEXT = 0xFFF2F5FA.toInt()
private val D_MUTED = 0xFF8B97AD.toInt()
private val D_MUTED_DIM = 0xFF4E5A70.toInt()
private val D_ACCENT = 0xFFE8B84A.toInt()
private val D_ACCENT_DIM = 0xFF2E2610.toInt()
private val D_ON_ACCENT = 0xFF14100A.toInt()
private val D_OK = 0xFF2BD48A.toInt()
private val D_OK_DIM = 0xFF0F2A1E.toInt()
private val D_ON_OK = 0xFF04150C.toInt()
private val D_WARN_DIM = 0xFF241C0C.toInt()
private val D_HEAD1 = 0xFF1A2740.toInt()
private val D_HEAD2 = 0xFF0A101C.toInt()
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

private val C_ERR = 0xFFFF6B6B.toInt()
private val C_ERR_DIM = 0xFF2E1518.toInt()
private val C_BLUE = 0xFF5B9CFF.toInt()
private val C_PURPLE = 0xFFA78BFA.toInt()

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
        C_FIELD = mix(C_BG, C_CARD, 0.55f)
        C_STROKE = mix(WHITE, C_CARD, 0.07f)
        C_FIELD_STROKE = mix(WHITE, C_CARD, 0.12f)
    }
    if (bg != null || text != null) {
        C_MUTED = mix(C_TEXT, C_BG, 0.52f)
        C_MUTED_DIM = mix(C_TEXT, C_BG, 0.28f)
    }
    if (accent != null || bg != null) {
        C_ACCENT_DIM = mix(C_ACCENT, C_BG, 0.16f)
        C_WARN_DIM = mix(C_ACCENT, C_BG, 0.09f)
    }
    if (accent != null) C_ON_ACCENT = if (lum(C_ACCENT) > 0.55f) D_ON_ACCENT else WHITE
    if (ok != null || bg != null) C_OK_DIM = mix(C_OK, C_BG, 0.14f)
    if (ok != null) C_ON_OK = if (lum(C_OK) > 0.55f) D_ON_OK else WHITE
    if (accent != null || bg != null || card != null) {
        C_HEAD1 = mix(C_ACCENT, C_BG, 0.18f)
        C_HEAD2 = mix(C_BG, C_CARD, 0.45f)
    }
}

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

    // UI / app state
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

    private val fields = linkedMapOf<String, EditText>()
    private lateinit var status: TextView
    private lateinit var clubHeader: TextView
    private lateinit var clubMeta: TextView
    private var coachHint: TextView? = null
    private lateinit var container: LinearLayout
    private lateinit var currentCard: LinearLayout
    private var logoView: View? = null
    private var primaryBtn: Button? = null

    // Continuous animations
    private var pulseAnimator: ValueAnimator? = null
    private var glowAnimator: ValueAnimator? = null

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

        val cached = prefs.getString("cfg", null)
        if (cached != null) {
            try { applyConfig(JSONObject(cached)) } catch (e: Exception) { applyConfig(null) }
        }
        buildUi()
        fetchConfig()
    }

    override fun onDestroy() {
        pulseAnimator?.cancel()
        glowAnimator?.cancel()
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
        pulseAnimator?.cancel()
        glowAnimator?.cancel()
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

    private fun cfgText(key: String): String {
        val v = cfg?.opt(key) ?: return ""
        return when (v) {
            is String -> v
            is JSONObject -> v.optString(lang, v.optString("en", ""))
            else -> ""
        }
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
                val raw = httpGet(CONFIG_URL + "?t=" + (System.currentTimeMillis() / 60000), 65536)
                    ?: return@Thread
                val text = String(raw, Charsets.UTF_8)
                val json = JSONObject(text)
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
                // Offline or bad config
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

    private fun shapeLeftAccent(fill: Int, accent: Int, radiusDp: Int = 18): LayerDrawable {
        val bg = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
        }
        val bar = GradientDrawable().apply {
            setColor(accent)
            cornerRadii = floatArrayOf(
                dp(radiusDp).toFloat(), 0f, 0f, dp(radiusDp).toFloat(),
                0f, dp(radiusDp).toFloat(), dp(radiusDp).toFloat(), 0f
            )
        }
        val layers = LayerDrawable(arrayOf(bg, bar))
        layers.setLayerInset(1, 0, 0, dp(320), 0) // thin left bar
        return layers
    }

    private fun lp(
        top: Int = 0,
        bottom: Int = 0,
        width: Int = ViewGroup.LayoutParams.MATCH_PARENT
    ): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(top), 0, dp(bottom))
        }

    private fun tv(text: String, size: Float, color: Int, family: String? = null, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (family != null) {
                typeface = Typeface.create(family, if (bold) Typeface.BOLD else Typeface.NORMAL)
            } else if (bold) {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        }

    private fun chip(text: String, bg: Int, fg: Int): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.08f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = shape(bg, 14)
        }

    private fun newCard(withAccent: Boolean = false, accentColor: Int = C_ACCENT): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = if (withAccent) {
                shapeLeftAccent(C_CARD, accentColor, 18)
            } else {
                shape(C_CARD, 18, C_STROKE, 1)
            }
            elevation = dp(2).toFloat()
        }
        container.addView(card, lp(bottom = 12))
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
            minimumHeight = dp(52)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            val base = shape(fill, 14, strokeColor, if (strokeColor != 0) 1 else 0)
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)
            setOnClickListener { action() }
        }

    private fun setStatus(msg: String, kind: Int) {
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
                intArrayOf(mix(WHITE, C_ACCENT, 0.4f), mix(BLACK, C_ACCENT, 0.12f))
            ).apply { cornerRadius = dp(16).toFloat() }
            layoutParams = params
        }
    }

    private fun langToggle(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(C_FIELD, 18, C_FIELD_STROKE, 1)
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
                background = if (active) shape(C_ACCENT, 14) else null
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
            "v1.3  •  ${t("terbaru", "latest")}" to t(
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

    // ---------- Animations ----------
    private fun runEntranceAnimation() {
        val children = mutableListOf<View>()
        for (i in 0 until container.childCount) {
            children.add(container.getChildAt(i))
        }
        children.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = dp(28).toFloat()
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((index * 45L).coerceAtMost(600L))
                .setDuration(420)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .start()
        }
    }

    private fun startContinuousAnimations() {
        // Subtle pulse on logo
        logoView?.let { logo ->
            pulseAnimator?.cancel()
            pulseAnimator = ValueAnimator.ofFloat(1f, 1.045f, 1f).apply {
                duration = 2400
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    val s = it.animatedValue as Float
                    logo.scaleX = s
                    logo.scaleY = s
                }
                start()
            }
        }

        // Soft glow pulse on primary import button
        primaryBtn?.let { btn ->
            glowAnimator?.cancel()
            glowAnimator = ValueAnimator.ofFloat(0.92f, 1.0f, 0.92f).apply {
                duration = 2800
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    btn.alpha = it.animatedValue as Float
                }
                start()
            }
        }
    }

    // ---------- Screen ----------
    private fun buildUi() {
        window.statusBarColor = C_BG
        window.navigationBarColor = C_BG
        coachHint = null
        logoView = null
        primaryBtn = null

        val scroll = ScrollView(this).apply {
            setBackgroundColor(C_BG)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(36))
        }
        scroll.addView(container)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)

        // ===== HEADER =====
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(C_HEAD1, C_HEAD2)
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), mix(C_ACCENT, C_STROKE, 0.25f))
            }
        }
        container.addView(header, lp(bottom = 12))

        // Top row: version + language
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            chip("v$APP_VERSION  •  LIVE", C_ACCENT_DIM, C_ACCENT),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topRow.addView(langToggle())
        header.addView(topRow, lp())

        // Brand row
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = makeLogo(62)
        logoView = logo
        brandRow.addView(logo)

        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val titleText = cfg?.optString("title", "")?.takeIf { it.isNotBlank() } ?: "RXNYZ SAVE EDITOR"
        val subtitleText = cfgText("subtitle").ifBlank {
            t("Premium Save Editor • eFootball Liga Utama 73", "Premium Save Editor • eFootball Liga Utama 73")
        }
        brandText.addView(tv(titleText, 20f, C_TEXT, "sans-serif-black"), lp())
        brandText.addView(tv(subtitleText, 12f, C_MUTED), lp(top = 3))
        brandRow.addView(brandText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(brandRow, lp(top = 16, bottom = 16))

        // Primary action
        val importBtn = button(
            t("📂  Import Save (.imlsave)", "📂  Import Save (.imlsave)"),
            C_ACCENT, C_ON_ACCENT, 0
        ) { openSave.launch(arrayOf("*/*")) }
        primaryBtn = importBtn
        header.addView(importBtn, lp())

        header.addView(
            button(
                t("📋  Changelog", "📋  Changelog"),
                C_FIELD, C_TEXT, C_FIELD_STROKE
            ) { showChangelog() },
            lp(top = 8)
        )

        // Update notice
        if (outdated()) {
            val url = updateUrl()
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = shape(C_ERR_DIM, 16, C_ERR, 1)
            }
            card.addView(
                tv("⬆  " + t("Versi baru diperlukan", "New version required"), 14f, C_ERR, "sans-serif-medium"),
                lp()
            )
            card.addView(tv(updateMessage(), 12f, C_TEXT), lp(top = 6))
            if (url.isNotEmpty()) {
                card.addView(
                    button("⬇  Download", C_ERR, 0xFF2A0A0A.toInt(), 0) { openUrl(url) },
                    lp(top = 12)
                )
            }
            container.addView(card, lp(bottom = 12))
        }

        // Announcement banner
        val bannerText = cfgText("banner")
        if (bannerText.isNotBlank()) {
            val banner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(13), dp(16), dp(13))
                background = shape(C_ACCENT_DIM, 16, C_ACCENT, 1)
            }
            banner.addView(tv("📢  $bannerText", 13f, C_ACCENT), lp())
            container.addView(banner, lp(bottom = 12))
        }

        // Club / status card
        val clubCard = newCard(withAccent = true, accentColor = C_ACCENT)
        clubHeader = tv("", 20f, C_TEXT, "sans-serif-medium")
        clubMeta = tv("", 13f, C_MUTED)
        status = chip("", C_FIELD, C_MUTED)
        clubCard.addView(clubHeader, lp())
        clubCard.addView(clubMeta, lp(top = 3))
        clubCard.addView(status, lp(top = 12, width = ViewGroup.LayoutParams.WRAP_CONTENT))

        // Finance
        addSection(t("💰  KEUANGAN KLUB", "💰  CLUB FINANCE"), C_ACCENT)
        addField(t("Total budget transfer (€M)", "Total transfer budget (€M)"), "club_budget")
        addField(t("Batas gaji mingguan (€K)", "Weekly wage cap (€K)"), "wage_cap")
        addField(t("Payroll mingguan (€K)", "Weekly payroll (€K)"), "payroll")
        addField(t("Dana dialokasikan ke gaji (€K)", "Funds allocated to wages (€K)"), "wage_alloc")

        // Revenue
        addSection(t("📈  PENDAPATAN TERCATAT (€M)", "📈  RECORDED REVENUE (€M)"), C_OK)
        addField(t("Pendapatan TV", "TV revenue"), "rev_tv")
        addField(t("Tiket matchday (total)", "Matchday tickets (total)"), "rev_matchday")
        addField(t("Sponsor", "Sponsorship"), "rev_sponsor")
        addField(t("Bonus kompetisi Eropa", "European competition bonus"), "rev_europe")

        // Operations
        addSection(t("🏢  OPERASIONAL", "🏢  OPERATIONS"), C_BLUE)
        addField(t("Biaya operasional bulanan (€M)", "Monthly operating costs (€M)"), "ops")

        // Coach
        if (showCoachCard()) {
            addSection(t("👔  PELATIH", "👔  COACH"), C_PURPLE)
            val hint = tv("", 12f, C_MUTED_DIM)
            coachHint = hint
            currentCard.addView(hint, lp(top = 4))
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
                lp(top = 14)
            )
        }

        // Actions
        container.addView(
            button(
                t("👁  Preview Perubahan", "👁  Preview Changes"),
                C_CARD, C_TEXT, C_FIELD_STROKE
            ) { preview() },
            lp(top = 6, bottom = 8)
        )
        container.addView(
            button(
                t("💾  Export Save Baru (.imlsave)", "💾  Export New Save (.imlsave)"),
                C_OK, C_ON_OK, 0
            ) { exportSave.launch(exportName()) },
            lp(bottom = 14)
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
            lp(top = 7)
        )
        note.addView(
            tv(
                t(
                    "🌐  Aplikasi mengambil pengaturan tampilan (tema, logo, pengumuman) dari server. File save kamu tidak pernah dikirim ke mana pun, semua proses edit terjadi di HP.",
                    "🌐  The app downloads its display settings (theme, logo, announcements) from a server. Your save file is never uploaded anywhere; all editing happens on your phone."
                ),
                12f, C_MUTED
            ),
            lp(top = 7)
        )
        container.addView(note, lp(bottom = 16))

        val footer = tv("RXNYZ Save Editor  •  v$APP_VERSION", 11f, C_MUTED_DIM)
        footer.gravity = Gravity.CENTER
        container.addView(footer, lp())

        refreshState()
        runEntranceAnimation()
        startContinuousAnimations()
    }

    private fun refreshState() {
        if (hasSave) {
            clubHeader.text = teamName
            clubMeta.text = t("Musim $season  •  Matchday $round", "Season $season  •  Matchday $round")
        } else {
            clubHeader.text = t("Belum ada save dibuka", "No save loaded")
            clubMeta.text = t("Import file save untuk mulai mengedit.", "Import a save file to start editing.")
        }

        val msg: String
        val kind: Int
        when (statusKey) {
            "loaded" -> {
                msg = t(
                    "Save terbaca  •  Klub ID $teamId  •  Kompetisi $compId  •  $loadedKb KB",
                    "Save loaded  •  Club ID $teamId  •  Competition $compId  •  $loadedKb KB"
                )
                kind = 1
            }
            "load_fail" -> {
                msg = t("Gagal membaca save: $statusArg", "Failed to read save: $statusArg")
                kind = 2
            }
            "export_ok" -> {
                msg = t("Export selesai  •  $statusArg", "Export done  •  $statusArg")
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
                "Atribut 0–99  •  Dompet di atas 2.147.483.647 bisa tampil aneh di game, tes pakai salinan",
                "Attributes 0–99  •  A wallet above 2,147,483,647 may display oddly in-game, test on a copy"
            )
            else -> t("Data pelatih tidak ditemukan di save ini.", "No coach data found in this save.")
        }

        setEditorEnabled(editorEnabled)
        setCoachEnabled(editorEnabled && hasCoach)
    }

    private fun addSection(title: String, accent: Int) {
        currentCard = newCard(withAccent = true, accentColor = accent)
        val head = tv(title, 13f, accent, "sans-serif-medium")
        head.letterSpacing = 0.08f
        currentCard.addView(head, lp(bottom = 2))
    }

    private fun addField(caption: String, key: String) {
        currentCard.addView(tv(caption, 12f, C_MUTED, "sans-serif-medium"), lp(top = 13, bottom = 5))
        val edit = EditText(this).apply {
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setTextColor(C_TEXT)
            setHintTextColor(C_MUTED_DIM)
            hint = t("Masukkan nilai", "Enter a value")
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(13), dp(14), dp(13))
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
            it.alpha = if (enabled) 1f else 0.42f
        }
    }

    private fun setCoachEnabled(enabled: Boolean) {
        COACH_KEYS.forEach {
            fields[it]?.isEnabled = enabled
            fields[it]?.alpha = if (enabled) 1f else 0.42f
        }
    }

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

    private fun fillCoachFields() {
        val co = coach ?: return
        val attrs = co.optJSONObject("attributes")
        val wallet = co.optJSONObject("wallet")
        fun fillIf(key: String, v: Double) {
            val f = fields[key] ?: return
            if (f.text.isNullOrEmpty()) put(key, v)
        }
        if (wallet != null) fillIf("coach_wallet", wallet.optDouble("balance_eur", 0.0))
        if (attrs != null) {
            fillIf("coach_coaching", attrs.optDouble("coaching", 0.0))
            fillIf("coach_negotiation", attrs.optDouble("negotiation", 0.0))
            fillIf("coach_youth", attrs.optDouble("youth", 0.0))
            fillIf("coach_management", attrs.optDouble("management", 0.0))
        }
    }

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
            val withCoach = coach != null && coachUi()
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
            ) + if (withCoach) listOf(
                "${t("Dompet pelatih", "Coach wallet")}: €${read("coach_wallet")}",
                "Coaching: ${read("coach_coaching")}",
                "Negotiation: ${read("coach_negotiation")}",
                "Youth: ${read("coach_youth")}",
                "Management: ${read("coach_management")}"
            ) else emptyList()
            val warn = if (withCoach && read("coach_wallet") > INT_LIMIT)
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
