package app.kawaii95.launcher.widgets

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kawaii95.launcher.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The newest note: its title, its path inside the folder (for Obsidian), and a few plain lines. */
data class NotePreview(val title: String, val path: String, val lines: List<String>)

/**
 * notes.exe: shows the most recently edited Markdown file in a folder the user picked once
 * (normally the Obsidian vault). Reading goes through the system's file picker permission (SAF),
 * so the launcher needs no storage permission.
 */
class NotesRepo(private val context: Context, private val settings: Settings) {
    var note by mutableStateOf<NotePreview?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    val hasFolder get() = settings.notesTree.isNotEmpty()

    /** Called with the folder the user picked in the system picker. */
    fun setFolder(tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val id = DocumentsContract.getTreeDocumentId(tree)
        settings.notesTree = tree.toString()
        settings.notesName = id.substringAfterLast('/').substringAfterLast(':').ifEmpty { "folder" }
        note = null
    }

    suspend fun load() {
        if (!hasFolder) return
        loading = true
        val tree = Uri.parse(settings.notesTree)
        note = withContext(Dispatchers.IO) {
            runCatching {
                val newest = newestMarkdown(tree, DocumentsContract.getTreeDocumentId(tree), "", 0)
                newest?.let { (docId, path) -> preview(tree, docId, path) }
            }.getOrNull()
        }
        loading = false
    }

    /** Opens the note in Obsidian (falls back to just opening Obsidian). */
    fun open() {
        val n = note
        val uri = if (n != null) {
            Uri.parse(
                "obsidian://open?vault=" + Uri.encode(settings.notesName) +
                    "&file=" + Uri.encode(n.path.removeSuffix(".md")),
            )
        } else null
        val tries = listOfNotNull(
            uri?.let { Intent(Intent.ACTION_VIEW, it) },
            context.packageManager.getLaunchIntentForPackage("md.obsidian"),
        )
        for (i in tries) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        Toast.makeText(context, "Obsidian isn't installed", Toast.LENGTH_SHORT).show()
    }

    private data class Found(val docId: String, val path: String, val modified: Long)

    /** Walks the folder (3 levels deep, skipping hidden folders like .obsidian) for the newest .md file. */
    private fun newestMarkdown(tree: Uri, parentId: String, prefix: String, depth: Int): Pair<String, String>? {
        var best: Found? = null
        fun visit(id: String, pre: String, d: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            val cols = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            context.contentResolver.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val childId = c.getString(0)
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (d < 3) visit(childId, "$pre$name/", d + 1)
                    } else if (name.endsWith(".md", ignoreCase = true)) {
                        val m = c.getLong(3)
                        if (best == null || m > best!!.modified) best = Found(childId, "$pre$name", m)
                    }
                }
            }
        }
        visit(parentId, prefix, depth)
        return best?.let { it.docId to it.path }
    }

    private fun preview(tree: Uri, docId: String, path: String): NotePreview {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(4096)
            val n = input.read(buf)
            if (n > 0) String(buf, 0, n) else ""
        }.orEmpty()
        return NotePreview(path.substringAfterLast('/').removeSuffix(".md"), path, plainLines(text).take(12))
    }
}

/** Markdown → a few plain lines: no front matter, headings, list marks, emphasis or link syntax. */
fun plainLines(md: String): List<String> {
    var body = md.replace("\r", "")
    if (body.startsWith("---\n")) {
        val end = body.indexOf("\n---", 4)
        if (end > 0) body = body.substring(body.indexOf('\n', end + 1).let { if (it < 0) body.length else it + 1 })
    }
    return body.lines().asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("```") }
        .map { line ->
            line
                .replace(Regex("^#{1,6}\\s+"), "")
                .replace(Regex("^([-*+]|\\d+\\.)\\s+(\\[[ xX]]\\s+)?"), "• ")
                .replace(Regex("^>\\s?"), "")
                .replace(Regex("!\\[\\[[^]]*]]"), "")
                .replace(Regex("\\[\\[([^]|]*)\\|([^]]*)]]"), "$2")
                .replace(Regex("\\[\\[([^]]*)]]"), "$1")
                .replace(Regex("!?\\[([^]]*)]\\([^)]*\\)"), "$1")
                .replace(Regex("(\\*\\*|__|\\*|_|`|~~|==)"), "")
                .trim()
        }
        .filter { it.isNotEmpty() && it != "•" }
        .toList()
}
