package com.allplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 把系统媒体库里的视频列出来，可选"只在某个文件夹里找"。
 *
 * 为什么不做全盘目录浏览？Android 11+ 分区存储下全盘遍历代价很高
 * （SAF DocumentFile 极慢，DocumentsContract 批量查询又要自己维护缓存）。
 * 自用场景 MediaStore 已经覆盖 99% 的片子，剩下用"打开文件"兜底。
 *
 * 搜索范围的实现分两条路：
 * 1. 主路径：拿 SAF 的 tree documentId 还原成相对路径，交给 MediaStore 的
 *    RELATIVE_PATH 过滤 —— 一条 SQL 就能筛完，速度与全库查询一样。
 * 2. 兜底：媒体库没索引到的地方（比如 `.nomedia` 目录、部分 App 私有导出），
 *    MediaStore 会返回 0 条，这时才用 DocumentsContract 遍历该目录。
 *    遍历有深度与数量上限，避免用户选了根目录后卡死。
 */
class MediaStoreRepository(private val context: Context) {

    suspend fun queryVideos(scope: FolderScope? = null): List<VideoItem> = withContext(Dispatchers.IO) {
        if (scope == null) return@withContext queryAll()
        val scoped = runCatching { queryScoped(scope) }.getOrDefault(emptyList())
        if (scoped.isNotEmpty()) scoped else queryByDocuments(scope)
    }

    /**
     * 「选集」用：当前视频**所在目录**里的全部视频（含它自己）。
     *
     * 先按 `_ID` 查出这一行的 `RELATIVE_PATH`（API 29+）或 `DATA`（老系统），
     * 再用它反查同目录 —— 还是一条 SQL，不遍历磁盘。
     * 含自己是有意的：选集列表要把"正在播的那一集"也列出来并标红。
     * SAF「打开文件」传进来的 document uri 在媒体库里没有 id，返回空列表即可。
     */
    suspend fun folderVideos(uri: Uri): List<VideoItem> = withContext(Dispatchers.IO) {
        val id = runCatching { ContentUris.parseId(uri) }.getOrNull()
            ?: return@withContext emptyList()
        val key = directoryKey(id) ?: return@withContext emptyList()
        read(key.selection, key.args)
    }

    // ------------------------------------------------------------------
    // MediaStore
    // ------------------------------------------------------------------

    private fun projection(): Array<String> = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.DURATION,
    )

    private fun queryAll(): List<VideoItem> = read(null, null)

    @Suppress("DEPRECATION")
    private fun queryScoped(scope: FolderScope): List<VideoItem> {
        val prefix = scope.relativePrefix() ?: return queryAll()

        // RELATIVE_PATH 是 API 29 才有的列，之前的版本用 DATA 前缀过滤
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            read(
                "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("$prefix%"),
            )
        } else {
            val dir = scope.absoluteDir() ?: return emptyList()
            read(
                "${MediaStore.Video.Media.DATA} LIKE ?",
                arrayOf("${dir.absolutePath}/%"),
            )
        }
    }

    private data class DirQuery(val selection: String, val args: Array<String>)

    @Suppress("DEPRECATION")
    private fun directoryKey(id: Long): DirQuery? {
        val api29 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val column = if (api29) {
            MediaStore.Video.Media.RELATIVE_PATH
        } else {
            MediaStore.Video.Media.DATA
        }
        val value = runCatching {
            context.contentResolver.query(
                ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                arrayOf(column),
                null,
                null,
                null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        return if (api29) {
            // RELATIVE_PATH 带结尾斜杠，直接等值比较就是"同目录"
            DirQuery("$column = ?", arrayOf(value))
        } else {
            DirQuery("$column LIKE ?", arrayOf("${value.substringBeforeLast('/')}/%"))
        }
    }

    private fun read(selection: String?, args: Array<String>?): List<VideoItem> {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val out = mutableListOf<VideoItem>()

        runCatching {
            context.contentResolver.query(collection, projection(), selection, args, sortOrder)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    out += VideoItem(
                        uri = ContentUris.withAppendedId(collection, id),
                        name = c.getString(nameCol) ?: "unknown",
                        durationMs = c.getLong(durCol),
                    )
                }
            }
        }
        return out
    }

    // ------------------------------------------------------------------
    // SAF 兜底遍历
    // ------------------------------------------------------------------

    private fun queryByDocuments(scope: FolderScope): List<VideoItem> {
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(scope.uri) }.getOrNull()
            ?: return emptyList()

        val out = mutableListOf<Pair<VideoItem, Long>>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue += rootId to 0
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_DOCUMENTS) {
            val (parentId, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(scope.uri, parentId)
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            runCatching {
                context.contentResolver.query(childrenUri, columns, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        visited++
                        if (visited >= MAX_DOCUMENTS) break

                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2) ?: ""
                        val modified = c.getLong(3)

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < MAX_DEPTH) queue += id to (depth + 1)
                            continue
                        }
                        if (!mime.startsWith("video/") &&
                            name.substringAfterLast('.', "").lowercase() !in VIDEO_EXTS
                        ) continue

                        out += VideoItem(
                            uri = DocumentsContract.buildDocumentUriUsingTree(scope.uri, id),
                            name = name,
                            durationMs = 0L,
                        ) to modified
                    }
                }
            }
        }
        return out.sortedByDescending { it.second }.map { it.first }
    }

    private companion object {
        const val MAX_DEPTH = 6
        const val MAX_DOCUMENTS = 3000

        val VIDEO_EXTS = setOf(
            "mkv", "mp4", "m4v", "avi", "ts", "m2ts", "mov", "wmv", "flv",
            "webm", "rmvb", "rm", "mpg", "mpeg", "3gp",
        )
    }
}

/** 供界面显示的文件夹名：优先查 SAF 的 DISPLAY_NAME，失败再退回路径末段。 */
fun folderLabel(context: Context, treeUri: Uri): String {
    val fromProvider = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    if (!fromProvider.isNullOrBlank()) return fromProvider

    val path = runCatching { DocumentsContract.getTreeDocumentId(treeUri).substringAfter(':', "") }
        .getOrDefault("")
        .trim('/')
    return path.substringAfterLast('/').ifBlank { "已选文件夹" }
}
