package com.xiaobai.yuanmazhenghe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.shapes.Capsule
import com.xiaobai.yuanmazhenghe.glass.GlassNavItem
import com.xiaobai.yuanmazhenghe.glass.LiquidGlassNav
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 蓝白企业配色：深蓝强调 #0A4DA1、深海军蓝标题、浅蓝灰底 #EEF3F9、
// 白色卡片（圆角 16 + 浅蓝描边）、标题 16 / 副文 12，克制专业。
// 液态玻璃结构不变，仅 tint/选中色随蓝白适配。
private val Accent = Color(0xFF0A4DA1)
private val AccentDark = Color(0xFF073A7A)
private val Ink = Color(0xFF12233A)
private val Sub = Color(0xFF5B6B7F)
private val CardBg = Color.White.copy(alpha = 0.96f)
private val CardBorder = Color(0xFFD9E4F2)
private val FieldBg = Color(0xFFEEF3F9)
private val WarnBg = Color(0xFFFFF4E0)
private val WarnInk = Color(0xFF8A5A00)

data class HistoryItem(
    val sourcePath: String,
    val outputPath: String,
    val sourceName: String,
    val sourceType: String,
    val textCount: Int,
    val time: Long
)

class MainActivity : ComponentActivity() {

    // ---- UI 状态（Activity 持有，横竖屏/切 tab 不丢） ----
    private var tab by mutableIntStateOf(0)
    private var path by mutableStateOf("")
    private var excludeDirs by mutableStateOf(true)
    private var includeSkipped by mutableStateOf(true)
    private var maxFileKB by mutableIntStateOf(1024)
    private var hasAccess by mutableStateOf(false)
    private var checkInfo by mutableStateOf<String?>(null)
    private var merging by mutableStateOf(false)
    private var mergeProgress by mutableIntStateOf(0)
    private var progressText by mutableStateOf("")
    private var mergeStatus by mutableStateOf("idle") // idle/running/done/failed
    private var resultPath by mutableStateOf<String?>(null)
    private var resultStats by mutableStateOf<String?>(null)
    private val logs = mutableStateListOf<String>()
    private val history = mutableStateListOf<HistoryItem>()
    private val handler = Handler(Looper.getMainLooper())
    private var crashNotice by mutableStateOf<String?>(null)

    private val pickZip = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res -> handlePickZip(res.resultCode, res.data) }
    private val pickDir = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res -> handlePickDir(res.resultCode, res.data) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashRecovery()
        crashNotice = intent?.getStringExtra("crash_notice")
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        loadPrefs()
        hasAccess = hasAllFilesAccess()
        // 不用 activity-compose（本地 Maven 镜像不可用时拉不到），ComposeView 等效
        setContentView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { App() }
        })
    }

    override fun onResume() {
        super.onResume()
        hasAccess = hasAllFilesAccess()
    }

    /**
     * 页面异常兜底：未捕获异常时记录日志并自动重启回整合页（默认首屏），
     * 顶部显示中文提示，不白屏/无响应；15 秒内重复崩溃则交回系统处理，
     * 避免重启死循环。
     */
    private fun installCrashRecovery() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val prefs = getSharedPreferences("ymzh", Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val last = prefs.getLong("last_crash_restart", 0L)
                if (now - last < 15_000L) {
                    defaultHandler?.uncaughtException(thread, throwable)
                    return@setDefaultUncaughtExceptionHandler
                }
                prefs.edit().putLong("last_crash_restart", now).apply()
                try {
                    val logFile = File(filesDir, "crash_log.txt")
                    logFile.writeText(
                        "time=$now\n" + android.util.Log.getStackTraceString(throwable)
                    )
                } catch (ignored: Exception) {
                }
                val restart = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra(
                        "crash_notice",
                        "刚才页面出现异常，已自动恢复到整合页。问题：" +
                            (throwable.message ?: throwable.javaClass.simpleName) +
                            "。如反复出现，请把此提示截图发给作者。"
                    )
                }
                val pending = PendingIntent.getActivity(
                    this, 1001, restart,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val alarm = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarm?.set(
                    AlarmManager.ELAPSED_REALTIME,
                    SystemClock.elapsedRealtime() + 300,
                    pending
                )
            } catch (ignored: Exception) {
            }
            Process.killProcess(Process.myPid())
        }
    }

    companion object {
        @Volatile
        private var crashHandlerInstalled = false
    }

    // ---------- 持久化 ----------
    private fun prefs() = getSharedPreferences("ymzh", Context.MODE_PRIVATE)

    private fun loadPrefs() {
        val p = prefs()
        path = p.getString("path", "") ?: ""
        excludeDirs = p.getBoolean("excludeDirs", true)
        includeSkipped = p.getBoolean("includeSkipped", true)
        maxFileKB = p.getInt("maxFileKB", 1024).coerceIn(64, 4096)
        try {
            val arr = JSONArray(p.getString("history", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                history.add(
                    HistoryItem(
                        o.optString("sourcePath"), o.optString("outputPath"),
                        o.optString("sourceName"), o.optString("sourceType"),
                        o.optInt("textCount"), o.optLong("time")
                    )
                )
            }
        } catch (ignored: Exception) {
        }
    }

    private fun saveDraft() {
        prefs().edit()
            .putString("path", path)
            .putBoolean("excludeDirs", excludeDirs)
            .putBoolean("includeSkipped", includeSkipped)
            .putInt("maxFileKB", maxFileKB)
            .apply()
    }

    private fun saveHistory() {
        val arr = JSONArray()
        history.forEach { h ->
            arr.put(
                JSONObject()
                    .put("sourcePath", h.sourcePath).put("outputPath", h.outputPath)
                    .put("sourceName", h.sourceName).put("sourceType", h.sourceType)
                    .put("textCount", h.textCount).put("time", h.time)
            )
        }
        prefs().edit().putString("history", arr.toString()).apply()
    }

    // ---------- 权限 ----------
    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    toast("请在系统设置 → 应用 → 源码整合工具 → 权限里打开「所有文件访问」")
                }
            }
        }
    }

    private fun toast(msg: String) =
        handler.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }

    private fun outputDirFile(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "yuanmazhenghe")

    private fun log(msg: String) {
        handler.post {
            logs.add(msg)
            if (logs.size > 200) logs.removeAt(0)
        }
    }

    // ---------- SAF ----------
    private fun launchZipPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
            )
        }
        try {
            pickZip.launch(intent)
        } catch (e: Exception) {
            toast("无法打开文件选择器：${e.message}")
        }
    }

    private fun launchDirPicker() {
        try {
            pickDir.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))
        } catch (e: Exception) {
            toast("无法打开文件夹选择器：${e.message}")
        }
    }

    private fun handlePickZip(resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        Thread {
            try {
                val name = queryDisplayName(uri) ?: "picked.zip"
                if (!name.lowercase().endsWith(".zip")) {
                    toast("请选择 .zip 文件（当前：$name）")
                    return@Thread
                }
                val realPath = resolvePrimaryPath(uri)
                val target = if (realPath != null && File(realPath).isFile) File(realPath) else {
                    val dir = File(cacheDir, "picked").apply { mkdirs() }
                    File(dir, name).also { copyUriTo(uri, it) }
                }
                handler.post {
                    path = target.absolutePath
                    saveDraft()
                    checkPath()
                }
            } catch (e: Exception) {
                toast("选择文件失败：${e.message}")
            }
        }.start()
    }

    private fun handlePickDir(resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK || data?.data == null) return
        val treeUri = data.data!!
        Thread {
            try {
                try {
                    val flags = data.flags and
                        (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    contentResolver.takePersistableUriPermission(treeUri, flags)
                } catch (ignored: Exception) {
                }
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                var name = treeDocId.substringAfterLast('/').substringAfterLast(':')
                if (name.isEmpty()) name = "文件夹"
                val realPath = if (treeDocId.startsWith("primary:"))
                    Environment.getExternalStorageDirectory().absolutePath + "/" +
                        treeDocId.substring("primary:".length)
                else null
                val targetPath: String
                if (realPath != null && File(realPath).isDirectory) {
                    targetPath = realPath
                } else {
                    val destRoot = File(File(cacheDir, "picked_dir"), name)
                    deleteRecursively(destRoot)
                    if (!destRoot.mkdirs()) throw Exception("无法创建缓存目录")
                    val stats = intArrayOf(0, 0)
                    copyTree(treeUri, treeDocId, destRoot, stats, 0)
                    log("已复制文件夹到缓存：${stats[0]} 个文件，跳过 ${stats[1]} 个")
                    targetPath = destRoot.absolutePath
                }
                handler.post {
                    path = targetPath
                    saveDraft()
                    checkPath()
                }
            } catch (e: Exception) {
                toast("选择文件夹失败：${e.message}")
            }
        }.start()
    }

    private fun copyUriTo(uri: Uri, target: File) {
        val input: InputStream = contentResolver.openInputStream(uri)
            ?: throw Exception("无法读取所选文件")
        input.use { ins ->
            FileOutputStream(target).use { out: OutputStream -> ins.copyTo(out, 65536) }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        try {
            contentResolver.query(uri, null, null, null, null)?.use { c: Cursor ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        } catch (ignored: Exception) {
        }
        return null
    }

    private fun resolvePrimaryPath(uri: Uri): String? {
        return try {
            val docId = DocumentsContract.getDocumentId(uri)
            if (docId != null && docId.startsWith("primary:"))
                Environment.getExternalStorageDirectory().absolutePath + "/" +
                    docId.substring("primary:".length)
            else null
        } catch (e: Exception) {
            null
        }
    }

    private fun deleteRecursively(f: File?) {
        if (f == null || !f.exists()) return
        f.listFiles()?.forEach { deleteRecursively(it) }
        f.delete()
    }

    private fun copyTree(treeUri: Uri, parentDocId: String, destDir: File, stats: IntArray, depth: Int) {
        if (depth > 64) { stats[1]++; return }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val docId = c.getString(0)
                    val displayName = c.getString(1)
                    val mime = c.getString(2)
                    if (displayName.isNullOrEmpty()) { stats[1]++; continue }
                    val safeName = displayName.replace("/", "_")
                    if (DocumentsContract.Document.MIME_TYPE_DIR == mime) {
                        val sub = File(destDir, safeName)
                        if (!sub.exists() && !sub.mkdirs()) { stats[1]++; continue }
                        copyTree(treeUri, docId, sub, stats, depth + 1)
                    } else {
                        if (stats[0] >= 20000) { stats[1]++; continue }
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        try {
                            copyUriTo(docUri, File(destDir, safeName))
                            stats[0]++
                        } catch (e: Exception) {
                            stats[1]++
                        }
                    }
                }
            } ?: stats[1]++
        } catch (e: Exception) {
            stats[1]++
        }
    }

    // ---------- 路径检查 ----------
    private data class PathInfo(val exists: Boolean, val type: String, val fileCount: Int, val capped: Boolean)

    private fun describePath(p: String): PathInfo {
        val f = File(p.trim())
        return when {
            f.isDirectory -> {
                val count = intArrayOf(0)
                val capped = booleanArrayOf(false)
                countFiles(f, count, capped, 0)
                PathInfo(true, "folder", count[0], capped[0])
            }
            f.isFile && f.name.lowercase().endsWith(".zip") -> {
                var n = -1
                try {
                    java.util.zip.ZipFile(f).use { n = it.size() }
                } catch (ignored: Exception) {
                }
                PathInfo(true, "zip", n, false)
            }
            f.isFile -> PathInfo(true, "file", -1, false)
            else -> PathInfo(false, "none", -1, false)
        }
    }

    private fun countFiles(dir: File, count: IntArray, capped: BooleanArray, depth: Int) {
        if (capped[0] || depth > 64) return
        dir.listFiles()?.forEach { child ->
            when {
                child.isDirectory -> countFiles(child, count, capped, depth + 1)
                child.isFile -> {
                    count[0]++
                    if (count[0] >= 20000) { capped[0] = true; return }
                }
            }
            if (capped[0]) return
        }
    }

    private fun checkPath() {
        val p = path.trim()
        if (p.isEmpty()) {
            checkInfo = "请先输入 zip 或文件夹路径"
            return
        }
        Thread {
            val info = describePath(p)
            val text = when {
                !info.exists -> "路径不存在或无权限读取，请检查"
                info.type == "folder" ->
                    "文件夹 · 约 ${info.fileCount}${if (info.capped) "+" else ""} 个文件"
                info.type == "zip" ->
                    "zip 包" + if (info.fileCount >= 0) " · ${info.fileCount} 个条目" else ""
                else -> "这是普通文件，只支持 .zip；整合目录请填文件夹路径"
            }
            handler.post { checkInfo = text }
        }.start()
    }

    // ---------- 整合 ----------
    private fun startMerge() {
        if (merging) return
        val p = path.trim()
        if (p.isEmpty()) { toast("请先输入 zip 或文件夹路径"); return }
        if (!hasAllFilesAccess()) {
            toast("需要先授予「所有文件访问」权限")
            return
        }
        merging = true
        mergeStatus = "running"
        mergeProgress = 0
        progressText = "准备中…"
        resultPath = null
        resultStats = null
        logs.clear()
        saveDraft()
        Thread {
            try {
                val source = File(p)
                if (!source.exists()) throw Exception("路径不存在，请检查：$p")
                if (source.isFile && !source.name.lowercase().endsWith(".zip"))
                    throw Exception("文件只支持 .zip；整合源码目录请填文件夹路径")
                log("开始整合（${if (source.isDirectory) "文件夹" else "zip"}）：$p")
                val options = MergeEngine.Options().apply {
                    excludeDirs = this@MainActivity.excludeDirs
                    includeSkipped = this@MainActivity.includeSkipped
                    maxFileBytes = maxFileKB.toLong() * 1024L
                }
                var lastSent = 0L
                val r = MergeEngine().mergePath(source, outputDirFile(), options) { percent, message ->
                    val now = System.currentTimeMillis()
                    if (percent >= 100 || now - lastSent >= 120) {
                        lastSent = now
                        handler.post {
                            mergeProgress = percent
                            progressText = message
                        }
                    }
                }
                handler.post {
                    merging = false
                    mergeStatus = "done"
                    mergeProgress = 100
                    progressText = "整合完成"
                    resultPath = r.outputPath
                    resultStats = "共 ${r.total} 个条目 · 已整合文本 ${r.textCount} · 跳过 ${r.skippedCount}"
                    log("完成：${r.outputPath}")
                    history.add(
                        0,
                        HistoryItem(p, r.outputPath, r.sourceName, r.sourceType, r.textCount, System.currentTimeMillis())
                    )
                    while (history.size > 10) history.removeAt(history.lastIndex)
                    saveHistory()
                    toast("整合完成")
                }
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotEmpty() } ?: e.toString()
                handler.post {
                    merging = false
                    mergeStatus = "failed"
                    progressText = "整合失败：$msg"
                    log("失败：$msg")
                    toast("整合失败：$msg")
                }
            }
        }.start()
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("yuanmazhenghe", text))
        toast("已复制")
    }

    // ================= UI =================
    @Composable
    private fun App() {
        val backdrop = rememberLayerBackdrop()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 900.dp && maxWidth > maxHeight
            // 背景层录制为 backdrop，供玻璃折射（Kyant 官方 LiquidBottomTabs 用法）
            Canvas(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color(0xFFF4F8FC), Color(0xFFEEF3F9), Color(0xFFE3EDF8))
                    )
                )
                fun orb(center: Offset, radius: Float, color: Color) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(color, color.copy(alpha = 0f)), center = center, radius = radius
                        ),
                        radius = radius, center = center
                    )
                }
                val w = size.width
                val h = size.height
                orb(Offset(w * 0.08f, h * 0.04f), w * 0.75f, Accent.copy(alpha = 0.18f))
                orb(Offset(w * 0.98f, h * 0.30f), w * 0.62f, Color(0xFF4DA3FF).copy(alpha = 0.18f))
                orb(Offset(w * 0.10f, h * 0.92f), w * 0.80f, Color(0xFF2E7CD6).copy(alpha = 0.18f))
                orb(Offset(w * 0.92f, h * 0.96f), w * 0.66f, Color(0xFF9CC8F5).copy(alpha = 0.20f))
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(
                        start = 16.dp, end = if (wide) 116.dp else 16.dp,
                        top = 10.dp, bottom = if (wide) 16.dp else 96.dp
                    )
                    .navigationBarsPadding()
            ) {
                // 顶部悬浮玻璃标题胶囊（蓝白 tint，玻璃结构不变）
                Row(
                    Modifier
                        .fillMaxWidth()
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                colorControls(0.03f, 1.06f, 2.1f)
                                blur(8f.dp.toPx())
                                lens(24f.dp.toPx(), 24f.dp.toPx())
                            },
                            onDrawSurface = { drawRect(Color(0xFFF2F7FD).copy(alpha = 0.62f)) }
                        )
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            "源码整合工具",
                            style = TextStyle(color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        )
                        BasicText(
                            "zip / 文件夹 → AI 易读 Markdown",
                            style = TextStyle(color = Sub, fontSize = 12.sp)
                        )
                    }
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(if (hasAccess) Accent.copy(alpha = 0.14f) else WarnBg)
                            .clickable { if (!hasAccess) requestAllFilesAccess() }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        BasicText(
                            if (hasAccess) "文件权限已授予" else "点此授予文件权限",
                            style = TextStyle(
                                color = if (hasAccess) AccentDark else WarnInk,
                                fontSize = 12.sp, fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier
                            .widthIn(max = 1240.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        crashNotice?.let { notice ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(WarnBg)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BasicText(
                                    notice,
                                    style = TextStyle(color = WarnInk, fontSize = 13.sp)
                                )
                                PillButton("知道了") { crashNotice = null }
                            }
                            Spacer(Modifier.height(2.dp))
                        }
                        when (tab) {
                            0 -> MergeTab(wide)
                            1 -> HistoryTab()
                            else -> AboutTab()
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            val items = listOf(
                GlassNavItem(R.drawable.ic_call_merge, "整合"),
                GlassNavItem(R.drawable.ic_update, "历史"),
                GlassNavItem(R.drawable.ic_info, "说明")
            )
            if (wide) {
                // 微信 Duo 式：大屏/横屏竖排玻璃胶囊贴右侧
                LiquidGlassNav(
                    items = items, selected = tab, onSelect = { tab = it },
                    backdrop = backdrop, accent = Accent, vertical = true,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp)
                        .width(76.dp)
                        .height(216.dp)
                )
            } else {
                LiquidGlassNav(
                    items = items, selected = tab, onSelect = { tab = it },
                    backdrop = backdrop, accent = Accent, vertical = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .height(64.dp)
                )
            }
        }
    }

    // ---------- 卡片与小组件 ----------
    @Composable
    private fun Card(title: String, content: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x120A2E5C), spotColor = Color(0x120A2E5C))
                .clip(RoundedCornerShape(16.dp))
                .background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.width(4.dp).height(16.dp)
                        .clip(RoundedCornerShape(2.dp)).background(Accent)
                )
                Spacer(Modifier.width(8.dp))
                BasicText(title, style = TextStyle(color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold))
            }
            content()
        }
    }

    @Composable
    private fun PillButton(
        text: String,
        primary: Boolean = false,
        enabled: Boolean = true,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        Box(
            modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        !enabled -> Color(0xFFC9D6E6)
                        primary -> Accent
                        else -> FieldBg
                    }
                )
                .then(if (primary) Modifier else Modifier.border(1.dp, CardBorder, RoundedCornerShape(10.dp)))
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text,
                style = TextStyle(
                    color = if (primary && enabled) Color.White else Ink,
                    fontSize = 14.sp, fontWeight = FontWeight.Medium
                )
            )
        }
    }

    @Composable
    private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(title, style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                BasicText(desc, style = TextStyle(color = Sub, fontSize = 12.sp))
            }
            Box(
                Modifier
                    .width(50.dp).height(30.dp)
                    .clip(Capsule())
                    .background(if (checked) Accent else Color(0xFFC9D6E6))
                    .clickable { onChange(!checked) }
                    .padding(3.dp)
            ) {
                Box(
                    Modifier
                        .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                        .size(24.dp)
                        .shadow(2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }

    @Composable
    private fun SizeSlider() {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("单文件大小上限", style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                    BasicText("超过的文本文件跳过并标注", style = TextStyle(color = Sub, fontSize = 12.sp))
                }
                BasicText(
                    "$maxFileKB KB",
                    style = TextStyle(color = AccentDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(Modifier.height(10.dp))
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width).coerceIn(0f, 1f)
                            maxFileKB = (64 + ((4096 - 64) * f / 64).toInt() * 64).coerceIn(64, 4096)
                            saveDraft()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            val f = (change.position.x / size.width).coerceIn(0f, 1f)
                            maxFileKB = (64 + ((4096 - 64) * f / 64).toInt() * 64).coerceIn(64, 4096)
                            saveDraft()
                        }
                    }
            ) {
                val fraction = (maxFileKB - 64).toFloat() / (4096 - 64)
                Box(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth().height(6.dp)
                        .clip(Capsule()).background(Color(0xFFDCE7F3))
                )
                Box(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth(fraction).height(6.dp)
                        .clip(Capsule()).background(Accent)
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (maxWidth - 24.dp) * fraction)
                        .size(24.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, Accent, CircleShape)
                )
            }
        }
    }

    // ---------- 整合页 ----------
    @Composable
    private fun MergeTab(wide: Boolean) {
        val inputCard: @Composable () -> Unit = {
            Card("输入源") {
                BasicText(
                    "输入 zip 包或文件夹路径，或用选择器选",
                    style = TextStyle(color = Sub, fontSize = 12.sp)
                )
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(FieldBg).padding(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    if (path.isEmpty()) {
                        BasicText(
                            "/storage/emulated/0/Download/xxx.zip",
                            style = TextStyle(color = Sub.copy(alpha = 0.7f), fontSize = 14.sp)
                        )
                    }
                    BasicTextField(
                        value = path,
                        onValueChange = { path = it; checkInfo = null; saveDraft() },
                        textStyle = TextStyle(color = Ink, fontSize = 14.sp),
                        cursorBrush = SolidColor(Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                checkInfo?.let {
                    BasicText(it, style = TextStyle(color = AccentDark, fontSize = 13.sp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("选择 zip", modifier = Modifier.weight(1f)) { launchZipPicker() }
                    PillButton("选择文件夹", modifier = Modifier.weight(1f)) { launchDirPicker() }
                    PillButton("检查路径", modifier = Modifier.weight(1f)) { checkPath() }
                }
            }
            Spacer(Modifier.height(14.dp))
            Card("整合选项") {
                SwitchRow("排除依赖/构建目录", ".git、node_modules、build 等不展开", excludeDirs) {
                    excludeDirs = it; saveDraft()
                }
                SwitchRow("清单包含跳过文件", "二进制/超限等在清单中标注原因", includeSkipped) {
                    includeSkipped = it; saveDraft()
                }
                SizeSlider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(R.drawable.ic_folder), null,
                        Modifier.size(18.dp), colorFilter = ColorFilter.tint(Sub)
                    )
                    Spacer(Modifier.width(6.dp))
                    BasicText(
                        "输出：${outputDirFile().absolutePath}",
                        style = TextStyle(color = Sub, fontSize = 12.sp)
                    )
                }
            }
            if (!hasAccess) {
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(WarnBg).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicText(
                        "需要「所有文件访问」权限",
                        style = TextStyle(color = WarnInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    BasicText(
                        "按路径读取 zip / 文件夹、写入 Download/yuanmazhenghe 都需要这个权限。点下面按钮去系统设置里给本应用打开，回来后即可整合。",
                        style = TextStyle(color = WarnInk, fontSize = 13.sp)
                    )
                    PillButton("去授权", primary = true) { requestAllFilesAccess() }
                }
            }
            Spacer(Modifier.height(14.dp))
            PillButton(
                if (merging) "整合中…" else "开始整合",
                primary = true, enabled = !merging, modifier = Modifier.fillMaxWidth()
            ) { startMerge() }
        }

        val progressCard: @Composable () -> Unit = {
            Card("执行与进度") {
                val statusText = when (mergeStatus) {
                    "running" -> "整合中"
                    "done" -> "已完成"
                    "failed" -> "失败"
                    else -> "待开始"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.clip(Capsule())
                            .background(
                                when (mergeStatus) {
                                    "done" -> Accent.copy(alpha = 0.14f)
                                    "failed" -> Color(0xFFFDE8E8)
                                    "running" -> Color(0xFFE3F0FF)
                                    else -> FieldBg
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        BasicText(statusText, style = TextStyle(color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                    }
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        progressText.ifEmpty { "尚未开始，填写路径后点「开始整合」。" },
                        style = TextStyle(color = Sub, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                    if (mergeStatus == "running" || mergeStatus == "done") {
                        BasicText("$mergeProgress%", style = TextStyle(color = AccentDark, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(Capsule()).background(Color(0xFFDCE7F3))
                ) {
                    Box(
                        Modifier.fillMaxWidth(mergeProgress / 100f).fillMaxHeight()
                            .clip(Capsule()).background(Accent)
                    )
                }
                Column(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0D2138)).padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (logs.isEmpty()) {
                        BasicText(
                            "日志输出将显示在这里",
                            style = TextStyle(color = Color(0xFF7E97B5), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        )
                    } else {
                        logs.forEach {
                            BasicText(
                                it,
                                style = TextStyle(color = Color(0xFFC9E2FF), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Card("整合结果") {
                if (resultPath == null) {
                    BasicText(
                        "整合完成后，输出文件路径与统计会显示在这里。",
                        style = TextStyle(color = Sub, fontSize = 13.sp)
                    )
                } else {
                    BasicText("输出文件", style = TextStyle(color = Sub, fontSize = 12.sp))
                    BasicText(resultPath!!, style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                    resultStats?.let {
                        BasicText(it, style = TextStyle(color = Sub, fontSize = 13.sp))
                    }
                    PillButton("复制结果路径", primary = true) { copyText(resultPath!!) }
                }
            }
        }

        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) { inputCard() }
                Column(Modifier.weight(1f)) { progressCard() }
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                inputCard()
                Spacer(Modifier.height(14.dp))
                progressCard()
            }
        }
    }

    // ---------- 历史页 ----------
    @Composable
    private fun HistoryTab() {
        Card("历史记录") {
            if (history.isEmpty()) {
                BasicText("暂无历史记录", style = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                BasicText(
                    "最近 10 次整合会保存在这里，点一条可回填路径。",
                    style = TextStyle(color = Sub, fontSize = 13.sp)
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        "最近 ${history.size} 次，点一条回填到整合页",
                        style = TextStyle(color = Sub, fontSize = 12.sp),
                        modifier = Modifier.weight(1f)
                    )
                    PillButton("清空") {
                        history.clear()
                        saveHistory()
                    }
                }
                val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                history.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(FieldBg)
                            .clickable {
                                path = h.sourcePath
                                checkInfo = null
                                saveDraft()
                                tab = 0
                                checkPath()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painterResource(
                                if (h.sourceType == "folder") R.drawable.ic_folder else R.drawable.ic_description
                            ),
                            null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Accent)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                h.sourceName.ifEmpty { h.sourcePath },
                                style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            )
                            BasicText(
                                "${fmt.format(Date(h.time))} · 已整合 ${h.textCount} 个文本",
                                style = TextStyle(color = Sub, fontSize = 12.sp)
                            )
                            BasicText(
                                h.outputPath,
                                style = TextStyle(color = Sub, fontSize = 11.sp)
                            )
                        }
                        Image(
                            painterResource(R.drawable.ic_chevron_right), null,
                            Modifier.size(20.dp), colorFilter = ColorFilter.tint(Sub)
                        )
                    }
                }
            }
        }
    }

    // ---------- 说明页 ----------
    @Composable
    private fun AboutTab() {
        Card("使用说明") {
            BasicText(
                "把手机里的 zip 源码包或文件夹目录，整合为一个 AI 易读的 Markdown 文件：完整目录树、文件清单（含跳过原因）、每个文本文件的相对路径与完整源码（代码块带语言标识）。整合好的 md 可直接发给 AI 阅读。",
                style = TextStyle(color = Ink, fontSize = 14.sp)
            )
            BasicText(
                "1. 在「整合」页输入 zip 或文件夹路径，或点「选择 zip / 选择文件夹」。\n2. 点「检查路径」确认类型与文件数，按需调整整合选项。\n3. 点「开始整合」，在进度与日志里看过程；完成后复制结果路径。",
                style = TextStyle(color = Ink, fontSize = 14.sp)
            )
            BasicText("输出目录", style = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            BasicText(
                "${outputDirFile().absolutePath}\n目录不存在会自动新建；文件名「名称_整合.md」，重名自动加序号、不覆盖。默认排除 .git、node_modules、build 等依赖/构建目录，二进制与图片只在清单中标注跳过；文本编码 UTF-8 优先、GBK 回退。",
                style = TextStyle(color = Ink, fontSize = 14.sp)
            )
            BasicText("权限说明", style = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            BasicText(
                "按路径读取 zip / 文件夹、写入输出目录，需要系统「所有文件访问」权限。未授予时顶部会提示并提供跳转；授权后回来即可使用。当前状态：${if (hasAccess) "已授予" else "未授予"}。",
                style = TextStyle(color = Ink, fontSize = 14.sp)
            )
            if (!hasAccess) {
                PillButton("去授权", primary = true) { requestAllFilesAccess() }
            }
            BasicText("关于", style = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            BasicText(
                "源码整合工具 v1.0（原生 Kotlin 版）· 作者：小白。界面为蓝白企业风，底部/侧边液态玻璃导航使用 Kyant Backdrop 真折射（Apache-2.0，许可在应用 assets/licenses）；横屏/大屏自动竖排贴右侧。",
                style = TextStyle(color = Sub, fontSize = 13.sp)
            )
        }
    }
}
