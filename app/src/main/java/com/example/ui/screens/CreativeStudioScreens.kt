package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.studio.ImageEditParams
import com.example.ui.components.CyberGlassCard
import com.example.ui.components.EmptyCyberState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.viewmodel.ActionUiState
import com.example.viewmodel.JeetMainViewModel
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageStudioScreen(
    viewModel: JeetMainViewModel,
    onOpenInEditor: () -> Unit
) {
    val genState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val variations by viewModel.imageVariations.collectAsStateWithLifecycle()
    val history by viewModel.generatedAssets.collectAsStateWithLifecycle()
    val lastFile by viewModel.lastSavedImageFile.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("Cyberpunk") }
    var selectedRatio by remember { mutableStateOf("16:9") }
    var variationCount by remember { mutableStateOf(1) }

    val styles = listOf(
        "Photorealistic", "Cinematic", "Anime", "Cyberpunk", "Professional",
        "Gaming", "Educational", "Business", "Social media", "YouTube thumbnail"
    )
    val ratios = listOf("16:9", "9:16", "1:1", "4:3", "3:4")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("AI Image Generation Studio", "Powered by Gemini Nano Banana 2.1", badge = "LIVE AI")

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Describe your image (বাংলা বা ইংরেজি)...") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_prompt_input")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Futuristic YouTube tech thumbnail with neon cyan glow",
                    "Cyberpunk anime gaming poster",
                    "Professional studio portrait background"
                ).forEach { preset ->
                    FilledTonalButton(onClick = { prompt = preset }) {
                        Text(preset.take(26) + "...", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Aspect Ratio:", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ratios.forEach { r ->
                    FilterChip(
                        selected = selectedRatio == r,
                        onClick = { selectedRatio = r },
                        label = { Text(r) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Style:", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                styles.forEach { st ->
                    FilterChip(
                        selected = selectedStyle == st,
                        onClick = { selectedStyle = st },
                        label = { Text(st, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Variations:", style = MaterialTheme.typography.labelMedium)
                FilterChip(selected = variationCount == 1, onClick = { variationCount = 1 }, label = { Text("1x") })
                FilterChip(selected = variationCount == 2, onClick = { variationCount = 2 }, label = { Text("2x") })
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.generateAiImage(prompt, selectedRatio, selectedStyle, variationCount) },
                enabled = genState !is ActionUiState.Loading && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("generate_image_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Generate Original Image")
            }
        }

        when (val state = genState) {
            is ActionUiState.Loading -> {
                CyberGlassCard(accentColor = CyberPurple) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text("Synthesizing image with Nano Banana 2.1 (30–60s)...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is ActionUiState.Error -> {
                CyberGlassCard(accentColor = MaterialTheme.colorScheme.error) {
                    Text("Image Generation Error", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(4.dp))
                    Text(state.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            is ActionUiState.Success -> {
                variations.forEachIndexed { idx, bmp ->
                    CyberGlassCard(accentColor = NeonGreen) {
                        Text("Variation ${idx + 1} (${bmp.width}x${bmp.height})", style = MaterialTheme.typography.labelMedium, color = NeonGreen)
                        Spacer(Modifier.height(8.dp))
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "AI Generated Image ${idx + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                viewModel.selectEditorBitmap(bmp)
                                onOpenInEditor()
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Open in Editor")
                                Spacer(Modifier.width(4.dp))
                                Text("Edit / Add Text")
                            }
                            lastFile?.let { file ->
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", null, prompt)
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share")
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sharesheet")
                                }
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", "com.whatsapp", prompt)
                                }) { Text("WhatsApp") }
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", "org.telegram.messenger", prompt)
                                }) { Text("Telegram") }
                            }
                        }
                    }
                }
            }
            else -> {}
        }

        SectionHeader("Saved Asset History (${history.size})")
        if (history.isEmpty()) {
            EmptyCyberState("No saved AI assets yet", "Generated images & thumbnails are saved safely to app storage.")
        } else {
            history.take(8).forEach { asset ->
                CyberGlassCard(accentColor = CyberPurple) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = File(asset.filePath),
                            contentDescription = asset.prompt,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.prompt.take(60), style = MaterialTheme.typography.bodyMedium)
                            Text("${asset.style} • ${asset.aspectRatio}", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                        }
                        IconButtonShareHelper(File(asset.filePath), asset.prompt, viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun IconButtonShareHelper(file: File, caption: String, viewModel: JeetMainViewModel) {
    FilledTonalButton(onClick = { viewModel.shareFileToTarget(file, "image/png", null, caption) }) {
        Icon(Icons.Default.Share, contentDescription = "Share Asset")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageEditorScreen(viewModel: JeetMainViewModel) {
    val editorBitmap by viewModel.editorBitmap.collectAsStateWithLifecycle()
    val aiEditState by viewModel.editorAiState.collectAsStateWithLifecycle()

    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var headline by remember { mutableStateOf("") }
    var subtext by remember { mutableStateOf("") }
    var targetAspect by remember { mutableStateOf("16:9 (1280x720)") }
    var aiInstruction by remember { mutableStateOf("") }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.selectEditorImageFromUri(it) }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        bmp?.let { viewModel.selectEditorBitmap(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("AI Image Editor & Thumbnail Studio", "Non-destructive local filters + Nano Banana AI edits")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Photo Picker")
            }
            OutlinedButton(
                onClick = { cameraPreviewLauncher.launch(null) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Camera")
            }
        }

        if (editorBitmap == null) {
            EmptyCyberState("Select or generate an image", "Pick a photo from Gallery, take a photo, or generate one in Image Studio.")
        } else {
            CyberGlassCard(accentColor = NeonCyan) {
                Image(
                    bitmap = editorBitmap!!.asImageBitmap(),
                    contentDescription = "Editor Canvas Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
            }

            // AI Image-to-Image Edit
            CyberGlassCard(accentColor = CyberPurple) {
                SectionHeader("AI Smart Edit (Background / Object / Enhance)")
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = aiInstruction,
                    onValueChange = { aiInstruction = it },
                    label = { Text("e.g., Remove background and replace with cyberpunk neon studio") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.applyAiImageEdit(aiInstruction) },
                    enabled = aiEditState !is ActionUiState.Loading && aiInstruction.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (aiEditState is ActionUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Editing with Gemini...")
                    } else {
                        Text("Apply AI Image Edit")
                    }
                }
                if (aiEditState is ActionUiState.Error) {
                    Text((aiEditState as ActionUiState.Error).message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }

            // Local Color, Crop & YouTube Typography Overlay
            CyberGlassCard(accentColor = NeonGreen) {
                SectionHeader("YouTube Thumbnail & Color Compositor")
                Text("Brightness: ${brightness.toInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -60f..60f)

                Text("Contrast: ${String.format("%.2f", contrast)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.6f..1.6f)

                Text("Saturation: ${String.format("%.2f", saturation)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0.0f..2.0f)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("16:9 (1280x720)", "1:1", "9:16", "Original").forEach { aspect ->
                        FilterChip(
                            selected = targetAspect == aspect,
                            onClick = { targetAspect = aspect },
                            label = { Text(aspect, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = headline,
                    onValueChange = { headline = it },
                    label = { Text("Thumbnail Headline (বাংলা / EN)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = subtext,
                    onValueChange = { subtext = it },
                    label = { Text("Subtitle Badge") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        viewModel.saveEditedLocalBitmap(
                            ImageEditParams(
                                brightness = brightness,
                                contrast = contrast,
                                saturation = saturation,
                                overlayHeadline = headline,
                                overlaySubtext = subtext,
                                targetAspect = targetAspect
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = CyberObsidian),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save New Edited Version / Thumbnail")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoStudioScreen(viewModel: JeetMainViewModel) {
    val videoInspection by viewModel.videoInspection.collectAsStateWithLifecycle()
    val scriptState by viewModel.videoNarrationScript.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("YouTube Shorts (9:16)") }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.inspectVideoUri(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("AI Video Studio", "Video inspection, Bengali script & voiceover studio")

        CyberGlassCard(accentColor = CyberAmber) {
            StatusPill(text = "EXTERNAL VIDEO GEN PROVIDER REQUIRED", color = CyberAmber)
            Spacer(Modifier.height(6.dp))
            Text(viewModel.videoProvider.setupInstructions, style = MaterialTheme.typography.bodySmall)
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("Local Video Inspector (Shorts / Reels / 16:9)")
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.VideoFile, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Select Video via Android Photo Picker")
            }
            videoInspection?.let { info ->
                Spacer(Modifier.height(8.dp))
                Text("Resolution: ${info.width}x${info.height} • Duration: ${info.durationSeconds}s", style = MaterialTheme.typography.bodyMedium)
                Text("Detected Format: ${info.orientationLabel}", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("AI Video Script & Bengali Narration")
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("YouTube Shorts (9:16)", "YouTube Landscape (16:9)", "Instagram Reels", "TikTok Vertical").forEach { fmt ->
                    FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("Video Topic or Product Promo...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.generateVideoNarrationScript(topic, format) },
                enabled = scriptState !is ActionUiState.Loading && topic.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Generate Script & Voiceover") }

            when (val s = scriptState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    Text(s.data, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { viewModel.voiceEngine.speak(s.data) }) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "Narrate Script")
                        Spacer(Modifier.width(6.dp))
                        Text("Preview Bengali Narration")
                    }
                }
                else -> {}
            }
        }
    }
}

@Composable
fun YouTubeStudioScreen(
    viewModel: JeetMainViewModel,
    onGenerateThumbnailFromPrompt: (String) -> Unit
) {
    val ytGenState by viewModel.youtubeGenState.collectAsStateWithLifecycle()
    val ytChannelState by viewModel.youtubeChannelState.collectAsStateWithLifecycle()
    val ytVideos by viewModel.youtubeVideos.collectAsStateWithLifecycle()
    val ytActionStatus by viewModel.youtubeActionStatus.collectAsStateWithLifecycle()
    val lastImageFile by viewModel.lastSavedImageFile.collectAsStateWithLifecycle()

    var topicInput by remember { mutableStateOf("") }
    var oauthTokenInput by remember { mutableStateOf("") }
    var targetVideoId by remember { mutableStateOf("") }
    var confirmThumbUpload by remember { mutableStateOf(false) }

    if (confirmThumbUpload) {
        AlertDialog(
            onDismissRequest = { confirmThumbUpload = false },
            title = { Text("Confirm YouTube Thumbnail Update") },
            text = { Text("Upload ${lastImageFile?.name} to YouTube video ID '$targetVideoId' via official thumbnails.set?") },
            confirmButton = {
                Button(onClick = {
                    confirmThumbUpload = false
                    viewModel.publishThumbnailToYouTube(oauthTokenInput, targetVideoId)
                }) { Text("Confirm Upload") }
            },
            dismissButton = {
                TextButton(onClick = { confirmThumbUpload = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader("YouTube Creator Studio", "Official YouTube Data API v3 + AI Growth Suite")

        // Channel OAuth Connection
        CyberGlassCard(accentColor = Color(0xFFFF4D6D)) {
            SectionHeader("YouTube OAuth 2.0 Channel Link", badge = "YOUTUBE DATA API v3", badgeColor = Color(0xFFFF4D6D))
            Spacer(Modifier.height(6.dp))
            Text(
                "Authorize your YouTube channel using an OAuth 2.0 Bearer access token (scopes: youtube.readonly, youtube.upload) to fetch real channel stats, video list, and upload thumbnails via thumbnails.set.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = oauthTokenInput,
                onValueChange = { oauthTokenInput = it },
                label = { Text("OAuth 2.0 Access Token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.connectYouTubeWithToken(oauthTokenInput) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Fetch Real YouTube Channel & Videos") }

            when (val ch = ytChannelState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(ch.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    Text("Channel: ${ch.data.title}", style = MaterialTheme.typography.titleMedium, color = NeonGreen)
                    Text(
                        "Subscribers: ${ch.data.subscriberCount} • Views: ${ch.data.viewCount} • Videos: ${ch.data.videoCount}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                else -> {}
            }

            if (ytVideos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Recent Channel Videos:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                ytVideos.take(5).forEach { v ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(v.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { targetVideoId = v.videoId }) { Text("Select") }
                    }
                }
            }

            if (lastImageFile != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetVideoId,
                    onValueChange = { targetVideoId = it },
                    label = { Text("Target YouTube Video ID for thumbnails.set") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { confirmThumbUpload = true },
                    enabled = oauthTokenInput.isNotBlank() && targetVideoId.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Upload Latest Generated Thumbnail (thumbnails.set)") }
            }

            if (!ytActionStatus.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(ytActionStatus!!, style = MaterialTheme.typography.bodySmall, color = NeonCyan)
            }
        }

        // AI Hook, Title, Description, Tags & Thumbnail Creator
        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("AI Hook, Title, Description & Tag Suite", badge = "GEMINI JSON")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = topicInput,
                onValueChange = { topicInput = it },
                label = { Text("Enter Video Topic (বাংলা / English)...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.generateYouTubeCreatorPackage(topicInput) },
                enabled = ytGenState !is ActionUiState.Loading && topicInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Generate Complete YouTube SEO Package") }

            when (val res = ytGenState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(12.dp))
                is ActionUiState.Error -> Text(res.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> {
                    val pkg = res.data
                    Spacer(Modifier.height(10.dp))
                    Text("Opening Hooks:", style = MaterialTheme.typography.titleMedium, color = NeonGreen)
                    pkg.hooks.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                    Spacer(Modifier.height(8.dp))
                    Text("SEO Titles:", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                    pkg.titles.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                    Spacer(Modifier.height(8.dp))
                    Text("Description:", style = MaterialTheme.typography.titleMedium, color = CyberPurple)
                    Text(pkg.description, style = MaterialTheme.typography.bodySmall)

                    Spacer(Modifier.height(8.dp))
                    Text("Tags: ${pkg.tags.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onGenerateThumbnailFromPrompt(pkg.thumbnailPrompt) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Generate 16:9 Thumbnail in Image Studio") }
                }
                else -> {}
            }
        }
    }
}
