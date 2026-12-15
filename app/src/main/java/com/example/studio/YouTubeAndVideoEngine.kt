package com.example.studio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query
import java.io.File
import java.util.concurrent.TimeUnit

data class YouTubeChannelStats(
    val channelId: String,
    val title: String,
    val subscriberCount: String,
    val viewCount: String,
    val videoCount: String
)

data class YouTubeVideoSummary(
    val videoId: String,
    val title: String,
    val publishedAt: String
)

data class VideoInspectionResult(
    val durationSeconds: Long,
    val width: Int,
    val height: Int,
    val orientationLabel: String
)

/**
 * Official YouTube Data API v3 Retrofit endpoints.
 * Requires user-authorized OAuth 2.0 Bearer access token with youtube.readonly / youtube.upload scopes.
 */
interface YouTubeDataApiService {
    @GET("youtube/v3/channels")
    suspend fun getMyChannel(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet,statistics",
        @Query("mine") mine: Boolean = true
    ): Response<ResponseBody>

    @GET("youtube/v3/search")
    suspend fun listMyVideos(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet",
        @Query("forMine") forMine: Boolean = true,
        @Query("type") type: String = "video",
        @Query("maxResults") maxResults: Int = 10
    ): Response<ResponseBody>

    @POST("https://www.googleapis.com/upload/youtube/v3/thumbnails/set")
    suspend fun setThumbnail(
        @Header("Authorization") bearerAuth: String,
        @Query("videoId") videoId: String,
        @Header("Content-Type") contentType: String = "image/png",
        @retrofit2.http.Body imageBody: RequestBody
    ): Response<ResponseBody>

    @Multipart
    @POST("https://www.googleapis.com/upload/youtube/v3/videos")
    suspend fun uploadVideo(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet,status",
        @Part("metadata") metadataJson: RequestBody,
        @Part videoFile: MultipartBody.Part
    ): Response<ResponseBody>
}

interface CloudVideoGenerationProvider {
    val providerName: String
    val isConfigured: Boolean
    val setupInstructions: String
}

class UnconfiguredVideoProvider : CloudVideoGenerationProvider {
    override val providerName: String = "Cloud AI Video Generation Provider (Veo / Runway / Luma)"
    override val isConfigured: Boolean = false
    override val setupInstructions: String =
        "Text-to-Video and Image-to-Video synthesis require a dedicated server-side video generation backend endpoint. " +
            "JEET AI ULTRA will never fake generated videos. You can inspect local videos, generate Bengali AI scripts & TTS voiceovers, " +
            "and prepare Shorts/Reels/Landscape packages right now."
}

object YouTubeAndVideoEngine {

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    val youtubeApi: YouTubeDataApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YouTubeDataApiService::class.java)
    }

    fun inspectLocalVideo(context: Context, uri: Uri): VideoInspectionResult? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val orient = when {
                h > w -> "Vertical (Shorts / Reels 9:16)"
                w > h -> "Landscape (YouTube 16:9)"
                else -> "Square (1:1)"
            }
            VideoInspectionResult(durationMs / 1000L, w, h, orient)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun uploadThumbnailToYouTube(
        accessToken: String,
        videoId: String,
        pngFile: File
    ): Result<String> {
        return try {
            val body = pngFile.asRequestBody("image/png".toMediaType())
            val resp = youtubeApi.setThumbnail("Bearer $accessToken", videoId, "image/png", body)
            if (resp.isSuccessful) {
                Result.success("Thumbnail updated via YouTube thumbnails.set for video $videoId")
            } else {
                Result.failure(IllegalStateException("YouTube API HTTP ${resp.code()}: ${resp.errorBody()?.string().orEmpty()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadVideoToYouTube(
        accessToken: String,
        videoFile: File,
        title: String,
        description: String,
        tags: List<String>,
        privacyStatus: String
    ): Result<String> {
        return try {
            val safePrivacy = if (privacyStatus in listOf("private", "unlisted", "public")) privacyStatus else "private"
            val escapedTags = tags.joinToString(",") { "\"${it.replace("\"", "")}\"" }
            val json = """
                {
                  "snippet": {
                    "title": "${title.replace("\"", "'").take(100)}",
                    "description": "${description.replace("\"", "'").take(4500)}",
                    "tags": [$escapedTags],
                    "categoryId": "22"
                  },
                  "status": {
                    "privacyStatus": "$safePrivacy"
                  }
                }
            """.trimIndent()
            val metaBody = json.toRequestBody("application/json; charset=utf-8".toMediaType())
            val videoPart = MultipartBody.Part.createFormData(
                "video",
                videoFile.name,
                videoFile.asRequestBody("video/*".toMediaType())
            )
            val resp = youtubeApi.uploadVideo("Bearer $accessToken", "snippet,status", metaBody, videoPart)
            if (resp.isSuccessful) {
                val raw = resp.body()?.string().orEmpty()
                Result.success("YouTube upload confirmed: $raw")
            } else {
                Result.failure(IllegalStateException("YouTube upload HTTP ${resp.code()}: ${resp.errorBody()?.string().orEmpty()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
