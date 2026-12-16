package com.mappscreen.tvlauncher.template

import android.content.res.AssetManager
import android.graphics.Typeface
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/** Read access to the files of one template (built-in assets or an installed folder). */
interface TemplateFiles {
    fun open(path: String): InputStream?
    fun typeface(path: String): Typeface?
    fun exists(path: String): Boolean = open(path)?.use { true } ?: false
}

object TemplatePaths {
    /** Normalizes a relative path inside a template; null if it tries to escape the template. */
    fun clean(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val p = path.replace('\\', '/').trim()
        if (p.startsWith("/") || p.contains(':')) return null
        val parts = p.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }
}

class AssetTemplateFiles(private val assets: AssetManager, private val base: String) : TemplateFiles {
    override fun open(path: String): InputStream? {
        val p = TemplatePaths.clean(path) ?: return null
        return try {
            assets.open("$base/$p")
        } catch (e: Exception) {
            null
        }
    }

    override fun typeface(path: String): Typeface? {
        val p = TemplatePaths.clean(path) ?: return null
        return try {
            Typeface.createFromAsset(assets, "$base/$p")
        } catch (e: Exception) {
            null
        }
    }
}

class DirTemplateFiles(private val dir: File) : TemplateFiles {
    private val root: String = dir.canonicalPath + File.separator

    private fun file(path: String): File? {
        val p = TemplatePaths.clean(path) ?: return null
        val f = File(dir, p)
        return if (f.isFile && f.canonicalPath.startsWith(root)) f else null
    }

    override fun open(path: String): InputStream? = file(path)?.let {
        try {
            FileInputStream(it)
        } catch (e: Exception) {
            null
        }
    }

    override fun typeface(path: String): Typeface? = file(path)?.let {
        try {
            Typeface.createFromFile(it)
        } catch (e: Exception) {
            null
        }
    }

    override fun exists(path: String): Boolean = file(path) != null
}

object Fonts {
    private val SYSTEM = setOf(
        "sans-serif", "sans-serif-light", "sans-serif-thin", "sans-serif-medium", "sans-serif-black",
        "sans-serif-condensed", "sans-serif-condensed-light", "sans-serif-smallcaps",
        "serif", "monospace", "casual", "cursive",
    )

    /** A system family name ("sans-serif-light") or a .ttf/.otf path inside the template. */
    fun resolve(spec: String?, files: TemplateFiles): Typeface? {
        val s = spec?.trim() ?: return null
        if (s.isEmpty()) return null
        if (s.lowercase() in SYSTEM) return Typeface.create(s.lowercase(), Typeface.NORMAL)
        return files.typeface(s)
    }
}
