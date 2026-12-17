package com.campus.network.core.network

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class CloudinaryUploadResult(
    val url: String,
    val bytes: Long,
    val publicId: String?
)

class CloudinaryUploader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    /**
     * Uploads an image and returns the Cloudinary secure URL.
     * Also registers the asset against the signed-in user's Patriarch storage quota.
     */
    suspend fun uploadFromUri(
        context: Context,
        uri: Uri,
        category: String = "other"
    ): Result<String> = uploadDetailedFromUri(context, uri, category).map { it.url }

    suspend fun uploadDetailedFromUri(
        context: Context,
        uri: Uri,
        category: String = "other"
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val uploadData = runCatching {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Could not open input stream from uri: $uri")
            val bytes = inputStream.use { it.readBytes() }
            val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
            val extension = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                mimeType.contains("gif") -> "gif"
                else -> "jpg"
            }
            Triple(bytes, mimeType, extension)
        }
        uploadData.fold(
            onSuccess = { (bytes, mimeType, extension) ->
                uploadDetailedBytes(
                    bytes,
                    fileName = "device_upload_${System.currentTimeMillis()}.$extension",
                    mimeType = mimeType,
                    category = category
                )
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun uploadBytes(
        bytes: ByteArray,
        fileName: String = "image_${System.currentTimeMillis()}.jpg",
        mimeType: String = "image/jpeg",
        category: String = "other"
    ): Result<String> = uploadDetailedBytes(bytes, fileName, mimeType, category).map { it.url }

    /**
     * Uploads an audio clip or voice note and returns the Cloudinary secure URL.
     */
    suspend fun uploadAudioFromUri(
        context: Context,
        uri: Uri,
        category: String = "feed_audio"
    ): Result<String> = withContext(Dispatchers.IO) {
        val uploadData = runCatching {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Could not open audio stream from uri: $uri")
            val bytes = inputStream.use { it.readBytes() }
            val rawMime = contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
            val mimeType = if (rawMime.isBlank() || rawMime == "application/octet-stream") {
                "audio/mp4"
            } else {
                rawMime
            }
            val extension = when {
                mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
                mimeType.contains("wav") -> "wav"
                mimeType.contains("ogg") -> "ogg"
                mimeType.contains("aac") -> "aac"
                mimeType.contains("3gpp") -> "3gp"
                mimeType.contains("webm") -> "webm"
                else -> "m4a"
            }
            Triple(bytes, mimeType, extension)
        }
        uploadData.fold(
            onSuccess = { (bytes, mimeType, extension) ->
                uploadDetailedAudioBytes(
                    bytes = bytes,
                    fileName = "feed_audio_${System.currentTimeMillis()}.$extension",
                    mimeType = mimeType,
                    category = category
                ).map { it.url }
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun uploadDetailedBytes(
        bytes: ByteArray,
        fileName: String = "image_${System.currentTimeMillis()}.jpg",
        mimeType: String = "image/jpeg",
        category: String = "other"
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.size <= 10 * 1024 * 1024) { "Image exceeds 10 MB" }
            require(mimeType in listOf("image/jpeg", "image/png", "image/webp", "image/gif")) {
                "Unsupported image type"
            }
            performSignedUpload(
                resourceType = "image",
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes,
                category = category
            )
        }
    }

    suspend fun uploadDetailedAudioBytes(
        bytes: ByteArray,
        fileName: String = "feed_audio_${System.currentTimeMillis()}.m4a",
        mimeType: String = "audio/mp4",
        category: String = "feed_audio"
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.size <= 15 * 1024 * 1024) { "Audio exceeds 15 MB" }
            val normalized = mimeType.trim().lowercase().let {
                if (it.isBlank() || it == "application/octet-stream") "audio/mp4" else it
            }
            require(normalized in SUPPORTED_AUDIO_MIME_TYPES) {
                "Unsupported audio type: $normalized"
            }
            performSignedUpload(
                resourceType = "video",
                fileName = fileName,
                mimeType = normalized,
                bytes = bytes,
                category = category
            )
        }
    }

    /**
     * Compresses an in-memory captured camera bitmap to JPEG and uploads it.
     */
    suspend fun uploadBitmap(
        bitmap: Bitmap,
        category: String = "channel_camera"
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        uploadDetailedBytes(
            bytes = stream.toByteArray(),
            fileName = "camera_${System.currentTimeMillis()}.jpg",
            mimeType = "image/jpeg",
            category = category
        )
    }

    /**
     * Uploads any document or file attachment (PDF, ZIP, DOCX, code, etc.) up to 15 MB.
     */
    suspend fun uploadRawFileFromUri(
        context: Context,
        uri: Uri,
        category: String = "channel_file"
    ): Result<CloudinaryUploadResult> = withContext(Dispatchers.IO) {
        val uploadData = runCatching {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Could not open file from uri: $uri")
            val bytes = inputStream.use { it.readBytes() }
            require(bytes.size <= 15 * 1024 * 1024) { "File exceeds 15 MB limit" }
            val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
            var resolvedName = "attachment_${System.currentTimeMillis()}"
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { resolvedName = it }
                    }
                }
            }
            Triple(bytes, mimeType, resolvedName)
        }
        uploadData.fold(
            onSuccess = { (bytes, mimeType, fileName) ->
                runCatching {
                    performSignedUpload(
                        resourceType = "auto",
                        fileName = fileName,
                        mimeType = mimeType,
                        bytes = bytes,
                        category = category
                    )
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    private suspend fun performSignedUpload(
        resourceType: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        category: String
    ): CloudinaryUploadResult {
        val signature = requestUploadSignature()
        val requestBody = MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("api_key", signature.apiKey)
            .addFormDataPart("timestamp", signature.timestamp)
            .addFormDataPart("folder", signature.folder)
            .addFormDataPart("signature", signature.signature)
            .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()

        val request = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/${signature.cloudName}/$resourceType/upload")
            .post(requestBody)
            .build()

        val uploaded = client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errorMsg = runCatching {
                    JSONObject(responseBody).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf(String::isNotBlank) ?: "HTTP ${response.code}: $responseBody"
                throw IllegalStateException("Cloudinary upload failed: $errorMsg")
            }
            val json = JSONObject(responseBody)
            val url = json.optString("secure_url").takeIf { it.isNotBlank() }
                ?: json.optString("url").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Cloudinary response missing secure_url")
            CloudinaryUploadResult(
                url = url,
                bytes = json.optLong("bytes").takeIf { it > 0L } ?: bytes.size.toLong(),
                publicId = json.optString("public_id").takeIf { it.isNotBlank() }
            )
        }

        registerMediaAsset(
            url = uploaded.url,
            bytes = uploaded.bytes,
            category = category,
            publicId = uploaded.publicId
        )
        return uploaded
    }

    private fun registerMediaAsset(
        url: String,
        bytes: Long,
        category: String,
        publicId: String?
    ) {
        runCatching {
            val accessToken = SupabaseSessionStore.accessToken() ?: return
            val payload = JSONObject().apply {
                put("p_asset_url", url)
                put("p_bytes", bytes)
                put("p_category", category)
                put("p_public_id", publicId)
            }.toString()
            val request = Request.Builder()
                .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/register_user_media_asset")
                .header("apikey", BuildConfig.SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(
                        TAG,
                        "register_user_media_asset failed HTTP ${response.code}: ${response.body?.string().orEmpty()}"
                    )
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "register_user_media_asset error: ${error.message}")
        }
    }

    private suspend fun requestUploadSignature(): UploadSignature {
        val accessToken = SupabaseSessionStore.validAccessToken(
            BuildConfig.SUPABASE_URL,
            BuildConfig.SUPABASE_ANON_KEY
        )
        val request = Request.Builder()
            .url("${BuildConfig.SUPABASE_URL}/functions/v1/cloudinary-signature")
            .header("apikey", BuildConfig.SUPABASE_ANON_KEY)
            .header("Authorization", "Bearer $accessToken")
            .post(ByteArray(0).toRequestBody(null))
            .build()

        return client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Could not prepare image upload: HTTP ${response.code}")
            }
            val json = JSONObject(responseBody)
            UploadSignature(
                cloudName = json.getString("cloudName"),
                apiKey = json.getString("apiKey"),
                folder = json.getString("folder"),
                timestamp = json.getString("timestamp"),
                signature = json.getString("signature")
            )
        }
    }

    private data class UploadSignature(
        val cloudName: String,
        val apiKey: String,
        val folder: String,
        val timestamp: String,
        val signature: String
    )

    companion object {
        private const val TAG = "CloudinaryUploader"
        private val SUPPORTED_AUDIO_MIME_TYPES = setOf(
            "audio/mp4",
            "audio/mp4a-latm",
            "audio/m4a",
            "audio/x-m4a",
            "audio/mpeg",
            "audio/mp3",
            "audio/aac",
            "audio/ogg",
            "audio/wav",
            "audio/x-wav",
            "audio/3gpp",
            "audio/webm"
        )
    }
}
