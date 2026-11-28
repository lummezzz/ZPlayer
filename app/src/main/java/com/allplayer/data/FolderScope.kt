package com.allplayer.data

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/**
 * 首页的"搜索范围"：用户通过 SAF（OpenDocumentTree）选中的一个文件夹。
 *
 * uri 是带持久化授权的 tree uri；label 只用于界面显示。
 * 之所以要单独存 label，是因为 tree uri 里的 documentId 对用户毫无意义
 * （primary:Movies/Anime 之类），界面上要显示"Anime"。
 */
data class FolderScope(
    val uri: Uri,
    val label: String,
) {

    private fun docId(): String? =
        runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()

    /** 卷标识：primary / home / 0000-1234（SD 卡）。 */
    private fun volume(): String =
        docId()?.substringBefore(':')?.takeIf { it.isNotBlank() } ?: "primary"

    /**
     * MediaStore 的相对路径前缀，形如 `Movies/Anime/`；选的是卷根目录时返回 null。
     * RELATIVE_PATH 与 SAF 的 documentId 都是"相对卷"的，所以可以直接对上。
     */
    fun relativePrefix(): String? {
        val path = docId()?.substringAfter(':', "")?.trim('/') ?: return null
        if (path.isEmpty()) return null
        return "$path/"
    }

    /** 对应的文件系统绝对目录；SD 卡等非主存储也能还原。 */
    fun absoluteDir(): File? {
        val path = docId()?.substringAfter(':', "")?.trim('/') ?: return null
        val root = when (volume().lowercase()) {
            "primary", "home" -> Environment.getExternalStorageDirectory()
            else -> File("/storage", volume())
        }
        return if (path.isEmpty()) root else File(root, path)
    }
}
