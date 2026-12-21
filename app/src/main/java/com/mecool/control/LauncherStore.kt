package com.mecool.control

import android.app.Dialog
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.ScrollView
import dadb.Dadb
import org.json.JSONObject
import java.io.File
import java.net.URL

private class L(val icon: String, val name: String, val pkg: String, val repo: String?,
    val ar: String, val fr: String, val en: String, val c1: String, val c2: String)

private val list = listOf(
    L("🖼️", "Projectivy", "com.spocky.projengmenu", "spocky/miproja1", "بوسترات وقنوات قابلة للتخصيص", "Affiches et chaînes personnalisables", "Customizable posters and channels", "#1565C0", "#0D47A1"),
    L("🪶", "Couchy", "com.conreo.couchytv", "conreo/couchy-launcher", "خفيف وسريع ومفتوح المصدر", "Léger, rapide, open source", "Light, fast, open source", "#00897B", "#004D40"),
    L("🎨", "Monet", "com.klevico.monet", "Klevico/Monet-Launcher", "ألوان ديناميكية", "Couleurs dynamiques", "Dynamic colors", "#6A1B9A", "#4527A0"),
    L("🕌", "Secreto TV", "com.secreto.tvlauncher", "mohamedlalah/SecretoTVLauncher", "خلفيات سينمائية ومواقيت الصلاة", "Fonds cinéma et heures de prière", "Cinematic wallpapers and prayer times", "#EF6C00", "#BF360C"),
    L("🍎", "AT4K", "com.overdevs.at4k", null, "تصميم شبيه بـ Apple TV", "Style Apple TV", "Apple TV style", "#546E7A", "#263238"),
    L("🌿", "Plume", "dev.plume", "aradhyas8/Plume_Launcher", "خفيف ومفتوح المصدر", "Léger et open source", "Light and open source", "#2E7D32", "#1B5E20")
)

private fun installed(d: Dadb, pkg: String) =
    d.shell("pm list packages").allOutput.lines().any { it.trim() == "package:$pkg" }

internal fun MainActivity.launcherStore() {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20))
        setBackgroundColor(Color.parseColor("#0D1225"))
    }
    val dialog = Dialog(this, android.R.style.Theme_Material_NoActionBar)
    list.forEach { l ->
        box.addView(button("${l.icon}  ${l.name}\n${t(l.ar, l.fr, l.en)}", l.c1, l.c2) { dialog.dismiss(); setup(l) },
            LinearLayout.LayoutParams(-1, dp(96)).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) })
    }
    dialog.setContentView(ScrollView(this).apply {
        layoutDirection = this@launcherStore.window.decorView.layoutDirection; addView(box)
    })
    dialog.show()
}

private fun MainActivity.setup(l: L) = job({ d ->
    var error = ""
    if (!installed(d, l.pkg) && l.repo != null) runCatching {
        val assets = JSONObject(URL("https://api.github.com/repos/${l.repo}/releases/latest").readText()).getJSONArray("assets")
        val urls = (0 until assets.length()).map { assets.getJSONObject(it).getString("browser_download_url") }
            .filter { val n = it.substringAfterLast('/').lowercase(); n.endsWith(".apk") && "x86" !in n && "debug" !in n }
        for (u in urls) {
            val f = File(cacheDir, "launcher.apk")
            URL(u).openStream().use { i -> f.outputStream().use { i.copyTo(it) } }
            val r = runCatching { d.install(f) }
            f.delete()
            if (r.isSuccess) break
            error = r.exceptionOrNull()?.message ?: ""
        }
    }.onFailure { error = it.message ?: "" }
    if (installed(d, l.pkg)) "OK" else {
        d.shell("am start -a android.intent.action.VIEW -d market://details?id=${l.pkg}")
        "STORE $error"
    }
}) { r ->
    if (r != "OK") show(t("ثبّته من متجر Play على التلفاز ثم اضغط عليه مجدداً", "Installez-le depuis le Play Store sur la TV puis réessayez",
        "Install it from Play Store on the TV, then tap it again") + "\n" + r.removePrefix("STORE "))
    else confirm(t("تعيين ${l.name} واجهة رئيسية؟", "Définir ${l.name} par défaut ?", "Set ${l.name} as home?")) { activate(l) }
}

private fun MainActivity.activate(l: L) = job({ d ->
    val home = "-a android.intent.action.MAIN -c android.intent.category.HOME"
    val comp = d.shell("cmd package query-activities --brief $home").allOutput.lines()
        .map { it.trim() }.firstOrNull { it.startsWith("${l.pkg}/") } ?: return@job "❌ HOME"
    val stock = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith")
    d.shell("appops set ${l.pkg} SYSTEM_ALERT_WINDOW allow")
    d.shell("cmd package set-home-activity $comp")
    stock.forEach { d.shell("pm disable-user --user 0 $it") }
    d.shell("input keyevent 3; sleep 2")
    // تحقق من نجاح التغيير، وإلا استرجع الواجهة الأصلية
    if ("${l.pkg}/" in d.shell("cmd package resolve-activity --brief $home").allOutput) "✅ ${l.name}" else {
        stock.forEach { d.shell("pm enable $it") }
        "❌ " + t("فشل التغيير، استُرجعت الواجهة الأصلية", "Échec, interface d’origine restaurée", "Failed, stock launcher restored")
    }
})
