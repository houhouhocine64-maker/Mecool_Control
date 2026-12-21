package com.mecool.control

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.*
import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {
    internal val io = Executors.newSingleThreadExecutor()
    internal var adb: Dadb? = null
    internal var lang = 0
    internal lateinit var status: TextView
    internal val prefs by lazy { getSharedPreferences("p", MODE_PRIVATE) }
    internal fun t(ar: String, fr: String, en: String) = arrayOf(ar, fr, en)[lang]
    internal fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    internal fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        lang = prefs.getInt("lang", 0)
        build()
    }

    internal fun bg(a: String, c: String) = StateListDrawable().apply {
        fun shape(focus: Boolean) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(a), Color.parseColor(c))).apply {
            cornerRadius = dp(16).toFloat()
            if (focus) setStroke(dp(4), Color.WHITE)
        }
        addState(intArrayOf(android.R.attr.state_focused), shape(true))
        addState(intArrayOf(android.R.attr.state_pressed), shape(true))
        addState(intArrayOf(), shape(false))
    }

    internal fun button(label: String, a: String = "#283593", c: String = "#1565C0", run: () -> Unit) =
        Button(this).apply {
            text = label; isAllCaps = false; textSize = 15f; setTextColor(Color.WHITE)
            background = bg(a, c); setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { run() }
            stateListAnimator = null
            setOnFocusChangeListener { v, f -> val z = if (f) 1.06f else 1f; v.animate().scaleX(z).scaleY(z).setDuration(120).start() }
        }

    internal fun build() {
        window.decorView.layoutDirection = if (lang == 0) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20)) }
        root.addView(TextView(this).apply {
            text = "📺  Mecool Control"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, dp(20), 0, dp(20))
            background = bg("#4A148C", "#0277BD")
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        status = TextView(this).apply { textSize = 14f; setTextColor(Color.LTGRAY); setPadding(0, dp(8), 0, dp(8)) }
        status.text = if (adb == null) t("غير متصل", "Non connecté", "Not connected") else t("متصل", "Connecté", "Connected")
        root.addView(button("🔌 " + t("اتصال بالجهاز", "Connecter l’appareil", "Connect device"), "#00695C", "#00897B") { connect() })
        root.addView(button("🌐 العربية / Français / English") {
            lang = (lang + 1) % 3; prefs.edit().putInt("lang", lang).apply(); build()
        })
        root.addView(status)
        root.addView(button("✨ " + t("متجر اللانشرات", "Boutique de launchers", "Launcher store"), "#AD1457", "#6A1B9A") { launcherStore() })
        val tools: List<Pair<String, () -> Unit>> = listOf(
            "⚡\n" + t("تسريع الحركات", "Accélérer les animations", "Faster animations") to { anim("0.5") },
            "🐢\n" + t("الحركات الافتراضية", "Animations normales", "Normal animations") to { anim("1") },
            "🛠️\n" + t("تحسينات عامة", "Optimisations", "General tweaks") to {
                sh("settings put global activity_manager_constants max_cached_processes=8; settings put secure send_action_app_error 0; settings put global wifi_sleep_policy 2") },
            "🚀\n" + t("وضع الأداء", "Mode performances", "Performance mode") to {
                pick(listOf("ON", "OFF")) { sh("cmd power set-fixed-performance-mode-enabled ${it == "ON"}") } },
            "🧹\n" + t("تنظيف الذاكرة المؤقتة", "Vider le cache", "Clear cache") to {
                sh("pm trim-caches 10737418240; df -h /storage/emulated/0") },
            "⚙️\n" + t("تحسين التطبيقات", "Compiler les applis", "Optimize apps") to { sh("cmd package compile -m speed-profile -a") },
            "⛔\n" + t("إغلاق تطبيقات الخلفية", "Fermer l’arrière-plan", "Close background apps") to {
                sh("for p in $(pm list packages -3 | cut -d: -f2); do [ \$p != $packageName ] && am force-stop \$p; done; am kill-all") },
            "▶️\n" + t("فتح تطبيق", "Ouvrir une appli", "Open app") to {
                apps { sh("monkey -p $it -c android.intent.category.LEANBACK_LAUNCHER 1 || monkey -p $it -c android.intent.category.LAUNCHER 1") } },
            "✖️\n" + t("إيقاف تطبيق", "Arrêter une appli", "Stop app") to { apps { sh("am force-stop $it") } },
            "🗑️\n" + t("مسح بيانات تطبيق", "Effacer les données", "Clear app data") to {
                apps { p -> confirm(p) { sh("pm clear $p") } } },
            "📦\n" + t("تثبيت APK", "Installer un APK", "Install APK") to { choose(1) },
            "📤\n" + t("إرسال ملف", "Envoyer un fichier", "Send file") to { choose(2) },
            "🎬\n" + t("فتح رابط فيديو", "Lire une URL", "Open video URL") to {
                ask("URL") { sh("am start -a android.intent.action.VIEW -d ${q(it)}") } },
            "⌨️\n" + t("إرسال نص", "Envoyer un texte", "Send text") to {
                ask(t("النص (بحروف لاتينية)", "Texte (sans accents)", "Text (Latin only)")) {
                    sh("input text ${q(it.replace(" ", "%s"))}; input keyevent 66") } },
            "📸\n" + t("لقطة شاشة", "Capture d’écran", "Screenshot") to { shot() },
            "🎮\n" + t("ريموت", "Télécommande", "Remote") to { remote() },
            "🏠\n" + t("تغيير الواجهة", "Changer de launcher", "Change launcher") to { launchers() },
            "↩️\n" + t("واجهة Google TV", "Restaurer Google TV", "Restore Google TV") to {
                sh("pm enable com.google.android.tungsten.setupwraith; pm enable com.google.android.apps.tv.launcherx; cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity; input keyevent 3") },
            "🔄\n" + t("إعادة التشغيل", "Redémarrer", "Reboot") to {
                confirm(t("إعادة التشغيل؟", "Redémarrer ?", "Reboot?")) { sh("reboot") } }
        )
        val palette = listOf("#1565C0" to "#0D47A1", "#00897B" to "#004D40", "#6A1B9A" to "#4527A0", "#EF6C00" to "#BF360C", "#C2185B" to "#880E4F")
        val cols = if (resources.configuration.screenWidthDp >= 600) 4 else 2
        tools.chunked(cols).forEach { items ->
            val row = LinearLayout(this)
            for (i in 0 until cols) {
                val item = items.getOrNull(i)
                val v = if (item == null) View(this) else run {
                    val c = palette[tools.indexOf(item) % palette.size]
                    button(item.first, c.first, c.second, item.second)
                }
                row.addView(v, LinearLayout.LayoutParams(0, dp(110), 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
            }
            root.addView(row)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0D1225")); addView(root) })
    }

    internal fun job(work: (Dadb) -> String, done: (String) -> Unit = { show(it) }) {
        val d = adb ?: return show(t("اتصل بالجهاز أولاً", "Connectez d’abord l’appareil", "Connect first"))
        status.text = "⏳ …"
        io.execute {
            val r = runCatching { work(d) }
            runOnUiThread {
                status.text = r.exceptionOrNull()?.let { "❌ ${it.message}" } ?: "✅"
                r.onSuccess(done)
            }
        }
    }
    internal fun sh(cmd: String) = job({ val r = it.shell(cmd); (if (r.exitCode == 0) "✅\n" else "❌\n") + r.allOutput })
    internal fun anim(s: String) = sh(listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        .joinToString("; ") { "settings put global $it $s" })

    internal fun connect() {
        ask(t("عنوان IP (على التيفي بوكس نفسه: 127.0.0.1)", "Adresse IP (sur la box : 127.0.0.1)", "IP address (on the box: 127.0.0.1)"),
            prefs.getString("ip", "192.168.0.18")!!) { ip ->
            prefs.edit().putString("ip", ip).apply()
            status.text = t("⏳ وافق على التصحيح من شاشة الجهاز", "⏳ Autorisez sur l’écran", "⏳ Accept the prompt on screen")
            io.execute {
                val r = runCatching {
                    val priv = File(filesDir, "adbkey"); val pub = File(filesDir, "adbkey.pub")
                    if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub)
                    adb?.close(); adb = null
                    val d = Dadb.create(ip.substringBefore(":"), ip.substringAfter(":", "5555").toInt(), AdbKeyPair.read(priv, pub))
                    d.shell("echo ok"); d
                }
                runOnUiThread {
                    adb = r.getOrNull()
                    status.text = if (adb != null) "✅ $ip" else "❌ ${r.exceptionOrNull()?.message}"
                }
            }
        }
    }

    internal fun show(s: String) { AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK", null).show() }
    internal fun confirm(s: String, ok: () -> Unit) {
        AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK") { _, _ -> ok() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
    internal fun ask(title: String, value: String = "", ok: (String) -> Unit) {
        val e = EditText(this).apply { setText(value); isSingleLine = true }
        AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton("OK") { _, _ -> val s = e.text.toString().trim(); if (s.isNotEmpty()) ok(s) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
    internal fun pick(items: List<String>, ok: (String) -> Unit) {
        AlertDialog.Builder(this).setItems(items.toTypedArray()) { _, i -> ok(items[i]) }.show()
    }
    internal fun apps(ok: (String) -> Unit) = job({ d ->
        d.shell("pm list packages -3").allOutput }) { out ->
        pick(out.lines().filter { it.startsWith("package:") }.map { it.substring(8).trim() }.filter { it != packageName }.sorted(), ok)
    }

    internal fun launchers() = job({ d ->
        d.shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME").allOutput }) { out ->
        val list = out.lines().map { it.trim() }.filter { "/" in it && " " !in it }
        pick(list) { c -> confirm(c) {
            val pkg = c.substringBefore("/")
            val stock = "com.google.android.apps.tv.launcherx"
            val check = "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep -q $pkg/"
            // لا نعتبر العملية ناجحة إلا بعد التحقق، وإلا نعيد الواجهة الأصلية
            val disable = if (pkg == stock) "" else "pm disable-user --user 0 $stock; "
            sh("cmd package set-home-activity $c && { $disable input keyevent 3; sleep 2; $check || { pm enable $stock; false; }; }")
        } }
    }

    internal fun shot() = job({ d ->
        val remote = "/sdcard/mecool_shot.png"; val f = File(cacheDir, "shot.png")
        d.shell("screencap -p $remote"); d.pull(f, remote); d.shell("rm $remote"); f.path }) { path ->
        val bmp = BitmapFactory.decodeFile(path) ?: return@job show("❌")
        AlertDialog.Builder(this).setView(ImageView(this).apply { setImageBitmap(bmp); adjustViewBounds = true })
            .setPositiveButton(t("حفظ", "Enregistrer", "Save")) { _, _ ->
                val ok = runCatching { MediaStore.Images.Media.insertImage(contentResolver, bmp, "mecool_${System.currentTimeMillis()}", "") }.getOrNull()
                show(if (ok != null) "✅" else "❌")
            }.setNegativeButton("OK", null).show()
    }

    internal fun remote() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }
        listOf(listOf("⬆️" to 19), listOf("⬅️" to 21, "OK" to 23, "➡️" to 22), listOf("⬇️" to 20),
            listOf("↩️" to 4, "🏠" to 3, "⏯️" to 85), listOf("🔉" to 25, "🔇" to 164, "🔊" to 24)).forEach { keys ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            keys.forEach { (label, code) ->
                row.addView(button(label) { job({ it.shell("input keyevent $code").allOutput }) {} },
                    LinearLayout.LayoutParams(dp(80), dp(60)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            box.addView(row)
        }
        AlertDialog.Builder(this).setView(box).setNegativeButton("✖", null).show()
    }

    internal fun choose(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        runCatching { startActivityForResult(i, code) }.onFailure {
            show(t("لا يوجد مدير ملفات على الجهاز", "Aucun sélecteur de fichiers", "No file picker available"))
        }
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri: Uri = data?.data ?: return
        val name = contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        } ?: "file"
        job({ d ->
            val f = File(cacheDir, File(name).name)
            contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
            try {
                if (code == 1) d.install(f) else d.push(f, "/sdcard/Download/${f.name}")
            } finally { f.delete() }
            "✅ $name"
        })
    }
}
