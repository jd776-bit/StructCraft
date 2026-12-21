package com.example.export

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.model.DownloadedFileRecord
import com.example.model.McStructureItem
import java.io.File

object StructureDownloadManager {

    private const val MINECRAFT_PACKAGE = "com.mojang.minecraftpe"
    private const val SUBFOLDER_NAME = "StructCraft"

    sealed interface OpenResult {
        data object OpenedInMinecraft : OpenResult
        data object OpenedSystemChooser : OpenResult
        data class Failed(val reason: String) : OpenResult
    }

    fun saveToDownloads(context: Context, structure: McStructureItem): DownloadedFileRecord {
        val fileName = structure.sanitizedFileName
        val shareUri = writeShareCacheFile(context, fileName, structure.rawBytes)

        val displayLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreDownloads(context, fileName, structure.rawBytes)
        } else {
            saveToAppExternalDownloads(context, fileName, structure.rawBytes)
        }

        return DownloadedFileRecord(
            structureId = structure.id,
            fileName = fileName,
            displayLocation = displayLocation,
            shareUri = shareUri,
            sizeBytes = structure.rawBytes.size,
            timestampMs = System.currentTimeMillis(),
        )
    }

    fun saveToCustomUri(
        context: Context,
        targetUri: Uri,
        structure: McStructureItem,
    ): DownloadedFileRecord {
        val fileName = structure.sanitizedFileName
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            out.write(structure.rawBytes)
            out.flush()
        } ?: throw IllegalStateException("No se pudo abrir la ubicación de destino.")

        val shareUri = writeShareCacheFile(context, fileName, structure.rawBytes)
        return DownloadedFileRecord(
            structureId = structure.id,
            fileName = fileName,
            displayLocation = "Carpeta seleccionada/$fileName",
            shareUri = shareUri,
            sizeBytes = structure.rawBytes.size,
            timestampMs = System.currentTimeMillis(),
        )
    }

    fun openInMinecraft(context: Context, shareUri: Uri, fileName: String): OpenResult {
        val minecraftIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(shareUri, "application/octet-stream")
            setPackage(MINECRAFT_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(minecraftIntent)
            OpenResult.OpenedInMinecraft
        } catch (_: ActivityNotFoundException) {
            // Fallback to generic Android chooser so user can pick Minecraft or file manager
            val genericView = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareUri, "application/octet-stream")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(genericView, "Abrir $fileName con…").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(chooser)
                OpenResult.OpenedSystemChooser
            } catch (e: Exception) {
                OpenResult.Failed(e.message ?: "No hay aplicaciones compatibles instaladas.")
            }
        } catch (e: Exception) {
            OpenResult.Failed(e.message ?: "Error al abrir Minecraft.")
        }
    }

    fun shareStructure(context: Context, shareUri: Uri, fileName: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Compartir $fileName").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    fun prepareShareUri(context: Context, structure: McStructureItem): Uri {
        return writeShareCacheFile(context, structure.sanitizedFileName, structure.rawBytes)
    }

    private fun writeShareCacheFile(context: Context, fileName: String, bytes: ByteArray): Uri {
        val dir = File(context.cacheDir, "structures").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            file,
        )
    }

    private fun saveViaMediaStoreDownloads(
        context: Context,
        fileName: String,
        bytes: ByteArray,
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveToAppExternalDownloads(context, fileName, bytes)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo crear el archivo en Descargas.")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("No se pudo escribir en Descargas.")

            val doneValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, doneValues, null, null)
            return "Descargas/$SUBFOLDER_NAME/$fileName"
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }
    }

    private fun saveToAppExternalDownloads(
        context: Context,
        fileName: String,
        bytes: ByteArray,
    ): String {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val targetDir = File(baseDir, SUBFOLDER_NAME).apply { mkdirs() }
        val targetFile = File(targetDir, fileName)
        targetFile.writeBytes(bytes)
        return "Android/data/${context.packageName}/files/Download/$SUBFOLDER_NAME/$fileName"
    }
}
