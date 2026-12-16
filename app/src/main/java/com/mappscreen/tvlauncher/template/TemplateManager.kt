package com.mappscreen.tvlauncher.template

import android.content.Context
import android.util.Log
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Built-in templates live in assets/templates/<id>/, installed ones in files/templates/<id>/.
 *
 * Installing validates everything: no paths outside the template, only images/fonts/JSON/text,
 * size and file-count limits. Templates are pure data (JSON + images + fonts) and can't run code.
 */
class TemplateManager(private val ctx: Context, private val prefs: LauncherPrefs) {

    val builtInIds: List<String> by lazy {
        (ctx.assets.list(ASSET_DIR) ?: emptyArray()).sorted().let { ids ->
            // The default template always comes first.
            ids.filter { it == DEFAULT_ID } + ids.filter { it != DEFAULT_ID }
        }
    }

    private val installedDir: File
        get() = File(ctx.filesDir, "templates").apply { mkdirs() }

    /** Template creators can drop .zip files or folders here (adb push) to install them. */
    val importDir: File?
        get() = ctx.getExternalFilesDir("import")

    @Volatile
    private var activeCache: Template? = null

    fun isBuiltIn(id: String) = id in builtInIds

    fun load(id: String): Template? = if (isBuiltIn(id)) loadBuiltIn(id) else loadInstalled(id)

    fun listAll(): List<Template> {
        val builtIn = builtInIds.mapNotNull { loadBuiltIn(it) }
        val installed = (installedDir.listFiles() ?: emptyArray())
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .sortedBy { it.name }
            .mapNotNull { loadInstalled(it.name) }
        return builtIn + installed
    }

    fun active(): Template {
        val id = prefs.activeTemplate
        activeCache?.let { if (it.id == id) return it }
        val t = load(id) ?: loadBuiltIn(DEFAULT_ID) ?: error("Default template missing from assets")
        activeCache = t
        return t
    }

    fun setActive(id: String) {
        activeCache = null
        prefs.activeTemplate = id
    }

    fun invalidate() {
        activeCache = null
    }

    @Synchronized
    fun delete(id: String) {
        if (isBuiltIn(id)) return
        File(installedDir, id).deleteRecursively()
        if (prefs.activeTemplate == id) setActive(DEFAULT_ID)
        invalidate()
    }

    private fun loadBuiltIn(id: String): Template? = try {
        val files = AssetTemplateFiles(ctx.assets, "$ASSET_DIR/$id")
        val text = files.open(TemplateParser.FILE)?.use { it.readBytes().toString(Charsets.UTF_8) }
        text?.let { TemplateParser.parse(it, files, builtIn = true) }
    } catch (e: Exception) {
        Log.w(TAG, "Built-in template $id is invalid", e)
        null
    }

    private fun loadInstalled(id: String): Template? {
        val dir = File(installedDir, id)
        val json = File(dir, TemplateParser.FILE)
        if (!json.isFile) return null
        return try {
            TemplateParser.parse(json.readText(), DirTemplateFiles(dir), builtIn = false, stamp = json.lastModified())
        } catch (e: Exception) {
            Log.w(TAG, "Installed template $id is invalid", e)
            null
        }
    }

    // ---- install -----------------------------------------------------------------------

    /** Installs a template .zip. Blocking: call it from a background thread. */
    @Synchronized
    fun install(input: InputStream): Template {
        val work = File(ctx.cacheDir, "tpl-" + System.nanoTime()).apply { mkdirs() }
        try {
            unzip(input, work)
            val root = findRoot(work) ?: throw TemplateException("template.json not found in the .zip")
            return installFromDir(root)
        } finally {
            work.deleteRecursively()
        }
    }

    /** Installs from an unpacked folder (validated copy). Blocking. */
    @Synchronized
    fun installFromDir(src: File): Template {
        val json = File(src, TemplateParser.FILE)
        if (!json.isFile) throw TemplateException("template.json not found")
        val parsed = TemplateParser.parse(json.readText(), DirTemplateFiles(src), builtIn = false)
        if (isBuiltIn(parsed.id)) throw TemplateException("the id \"${parsed.id}\" is reserved by a built-in template")

        val staging = File(installedDir, ".staging-${parsed.id}")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            copyValidated(src, staging, Budget())
            val dest = File(installedDir, parsed.id)
            dest.deleteRecursively()
            if (!staging.renameTo(dest)) {
                staging.copyRecursively(dest, overwrite = true)
            }
        } finally {
            staging.deleteRecursively()
        }
        invalidate()
        return loadInstalled(parsed.id) ?: throw TemplateException("installation failed")
    }

    /** Installs every .zip / template folder found in [importDir]. Blocking. */
    @Synchronized
    fun importPending(): List<Pair<String, Result<Template>>> {
        val dir = importDir ?: return emptyList()
        val items = (dir.listFiles() ?: return emptyList()).filter {
            (it.isFile && it.name.endsWith(".zip", ignoreCase = true)) ||
                (it.isDirectory && findRoot(it) != null)
        }
        return items.sortedBy { it.lastModified() }.map { f ->
            val result = runCatching {
                if (f.isDirectory) installFromDir(findRoot(f)!!) else f.inputStream().use { install(it) }
            }
            f.deleteRecursively()
            f.name to result
        }
    }

    private class Budget {
        var files = 0
        var bytes = 0L
    }

    private fun unzip(input: InputStream, dest: File) {
        val budget = Budget()
        val root = dest.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(input)).use { zis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = TemplatePaths.clean(entry.name)
                    ?: throw TemplateException("invalid path in the .zip: ${entry.name}")
                if (isJunk(name) || !isAllowed(name)) continue
                if (++budget.files > MAX_FILES) throw TemplateException("too many files (max $MAX_FILES)")
                val out = File(dest, name)
                if (!out.canonicalPath.startsWith(root)) throw TemplateException("invalid path in the .zip: ${entry.name}")
                out.parentFile?.mkdirs()
                var size = 0L
                FileOutputStream(out).use { os ->
                    while (true) {
                        val n = zis.read(buf)
                        if (n < 0) break
                        size += n
                        budget.bytes += n
                        if (size > MAX_FILE_BYTES) throw TemplateException("file too large: $name")
                        if (budget.bytes > MAX_TOTAL_BYTES) throw TemplateException("template too large (max 25 MB)")
                        os.write(buf, 0, n)
                    }
                }
            }
        }
    }

    private fun copyValidated(src: File, dest: File, budget: Budget) {
        val children = src.listFiles() ?: return
        for (f in children) {
            if (f.name.startsWith(".") || f.name.equals("__MACOSX", ignoreCase = true)) continue
            val out = File(dest, f.name)
            if (f.isDirectory) {
                out.mkdirs()
                copyValidated(f, out, budget)
            } else if (f.isFile && isAllowed(f.name) && !isJunk(f.name)) {
                if (++budget.files > MAX_FILES) throw TemplateException("too many files (max $MAX_FILES)")
                if (f.length() > MAX_FILE_BYTES) throw TemplateException("file too large: ${f.name}")
                budget.bytes += f.length()
                if (budget.bytes > MAX_TOTAL_BYTES) throw TemplateException("template too large (max 25 MB)")
                f.copyTo(out, overwrite = true)
            }
        }
    }

    private fun findRoot(dir: File): File? {
        if (File(dir, TemplateParser.FILE).isFile) return dir
        val subs = dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "__MACOSX" }
            ?: return null
        if (subs.size == 1 && File(subs[0], TemplateParser.FILE).isFile) return subs[0]
        return null
    }

    private fun isJunk(path: String): Boolean {
        val name = path.substringAfterLast('/')
        return path.startsWith("__MACOSX/") || name.startsWith(".") || name.equals("Thumbs.db", ignoreCase = true)
    }

    private fun isAllowed(path: String) = path.substringAfterLast('.', "").lowercase() in ALLOWED_EXT

    companion object {
        const val DEFAULT_ID = "noche"
        private const val ASSET_DIR = "templates"
        private const val TAG = "TemplateManager"
        const val MAX_TOTAL_BYTES = 25L * 1024 * 1024
        const val MAX_FILE_BYTES = 12L * 1024 * 1024
        const val MAX_FILES = 300
        private val ALLOWED_EXT = setOf("json", "png", "jpg", "jpeg", "webp", "ttf", "otf", "txt", "md")
    }
}
