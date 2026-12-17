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
import com.example.ai.providers.AiProviderId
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
import java.util.Locale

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
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeImageProvider by viewModel.activeImageProvider.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("Cyberpunk") }
    var selectedRatio by remember { mutableStateOf("16:9") }
    var variationCount by remember { mutableStateOf(1) }

    val styles = listOf(
        "Photorealistic" to "ফটোরিয়ালিস্টিক",
        "Cinematic" to "সিনেমাটিক",
        "Anime" to "অ্যানিমে",
        "Cyberpunk" to "সাইবারপাঙ্ক",
        "Professional" to "প্রফেশনাল",
        "Gaming" to "গেমিং",
        "Educational" to "শিক্ষামূলক",
        "Business" to "ব্যবসা",
        "Social media" to "সোশ্যাল মিডিয়া",
        "YouTube thumbnail" to "ইউটিউব থাম্বনেইল"
    )
    val ratios = listOf("16:9", "9:16", "1:1", "4:3", "3:4")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "এআই ছবি তৈরি স্টুডিও",
            subtitle = "সক্রিয় ইঞ্জিন: ${activeImageProvider.displayNameBn}",
            badge = activeImageProvider.displayNameBn.take(20)
        )

        CyberGlassCard(accentColor = CyberPurple) {
            Text("ছবি তৈরির AI প্রোভাইডার:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = settings.preferredImageProvider == "AUTO",
                    onClick = { viewModel.setPreferredImageProvider("AUTO") },
                    label = { Text("স্বয়ংক্রিয় ক্রম", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("image_provider_AUTO")
                )
                AiProviderId.imageProviders.forEach { p ->
                    FilterChip(
                        selected = settings.preferredImageProvider == p.id,
                        onClick = { viewModel.setPreferredImageProvider(p.id) },
                        label = { Text(p.displayNameBn, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("image_provider_${p.id}")
                    )
                }
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("কেমন ছবি তৈরি করতে চাও? (বাংলা বা ইংরেজিতে লেখো)...") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_prompt_input")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "নিওন নীল আলোর ফিউচারিস্টিক ইউটিউব টেক থাম্বনেইল" to "ইউটিউব টেক থাম্বনেইল",
                    "সাইবারপাঙ্ক অ্যানিমে গেমিং পোস্টার" to "গেমিং পোস্টার",
                    "আধুনিক প্রফেশনাল স্টুডিও পোর্ট্রেট ব্যাকগ্রাউন্ড" to "স্টুডিও পোর্ট্রেট"
                ).forEach { (presetPrompt, label) ->
                    FilledTonalButton(onClick = { prompt = presetPrompt }) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("ছবির অনুপাত (Aspect Ratio):", style = MaterialTheme.typography.labelMedium)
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
            Text("ছবির ধরন (স্টাইল):", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                styles.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedStyle == key,
                        onClick = { selectedStyle = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ছবির সংখ্যা:", style = MaterialTheme.typography.labelMedium)
                FilterChip(selected = variationCount == 1, onClick = { variationCount = 1 }, label = { Text("১টি") })
                FilterChip(selected = variationCount == 2, onClick = { variationCount = 2 }, label = { Text("২টি") })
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
                Text("নতুন এআই ছবি তৈরি করুন")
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
                        Text("মায়াবতী ছবি তৈরি করছে... ৩০-৬০ সেকেন্ড লাগতে পারে বেবি।", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is ActionUiState.Error -> {
                CyberGlassCard(accentColor = MaterialTheme.colorScheme.error) {
                    Text("ছবি তৈরিতে সমস্যা", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(4.dp))
                    Text(state.message, style = MaterialTheme.typography.bodySmall)
                }
            }
            is ActionUiState.Success -> {
                variations.forEachIndexed { idx, bmp ->
                    CyberGlassCard(accentColor = NeonGreen) {
                        Text("ছবি ${idx + 1} (${bmp.width}x${bmp.height})", style = MaterialTheme.typography.labelMedium, color = NeonGreen)
                        Spacer(Modifier.height(8.dp))
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "এআই তৈরি ছবি ${idx + 1}",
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
                                Icon(Icons.Default.Edit, contentDescription = "এডিটরে খুলুন")
                                Spacer(Modifier.width(4.dp))
                                Text("এডিট / লেখা যোগ করুন")
                            }
                            lastFile?.let { file ->
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", null, prompt)
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = "শেয়ার")
                                    Spacer(Modifier.width(4.dp))
                                    Text("শেয়ার করুন")
                                }
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", "com.whatsapp", prompt)
                                }) { Text("হোয়াটসঅ্যাপ") }
                                FilledTonalButton(onClick = {
                                    viewModel.shareFileToTarget(file, "image/png", "org.telegram.messenger", prompt)
                                }) { Text("টেলিগ্রাম") }
                            }
                        }
                    }
                }
            }
            else -> {}
        }

        SectionHeader("সংরক্ষিত ছবির ইতিহাস (${history.size})")
        if (history.isEmpty()) {
            EmptyCyberState("এখনো কোনো ছবি সেভ করা নেই", "তৈরি করা ছবি ও থাম্বনেইল এখানে নিরাপদে সংরক্ষিত থাকবে।")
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
        Icon(Icons.Default.Share, contentDescription = "ছবি শেয়ার করুন")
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
        SectionHeader("ছবি ও থাম্বনেইল এডিটর", "রঙ ফিল্টার, ইউটিউব লেখা এবং স্মার্ট এআই এডিটিং")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("গ্যালারি থেকে ছবি")
            }
            OutlinedButton(
                onClick = { cameraPreviewLauncher.launch(null) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ক্যামেরা")
            }
        }

        if (editorBitmap == null) {
            EmptyCyberState("কোনো ছবি নির্বাচন করা হয়নি", "গ্যালারি বা ক্যামেরা থেকে ছবি নিন অথবা এআই স্টুডিও থেকে ছবি তৈরি করুন।")
        } else {
            CyberGlassCard(accentColor = NeonCyan) {
                Image(
                    bitmap = editorBitmap!!.asImageBitmap(),
                    contentDescription = "এডিটর প্রিভিউ",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
            }

            // এআই স্মার্ট এডিট
            CyberGlassCard(accentColor = CyberPurple) {
                SectionHeader("এআই স্মার্ট এডিট (ব্যাকগ্রাউন্ড বা পরিবর্তন)")
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = aiInstruction,
                    onValueChange = { aiInstruction = it },
                    label = { Text("যেমন: ব্যাকগ্রাউন্ড সরিয়ে নিওন স্টুডিও দাও") },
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
                        Text("মায়াবতী ছবি এডিট করছে...")
                    } else {
                        Text("এআই দিয়ে এডিট করুন")
                    }
                }
                if (aiEditState is ActionUiState.Error) {
                    Text((aiEditState as ActionUiState.Error).message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }

            // রঙ ও থাম্বনেইল কম্পোজিটর
            CyberGlassCard(accentColor = NeonGreen) {
                SectionHeader("থাম্বনেইল লেখা ও রঙ সমন্বয়")
                Text("উজ্জ্বলতা: ${brightness.toInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -60f..60f)

                Text("কনট্রাস্ট: ${String.format(Locale.US, "%.2f", contrast)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.6f..1.6f)

                Text("স্যাচুরেশন: ${String.format(Locale.US, "%.2f", saturation)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0.0f..2.0f)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "16:9 (1280x720)" to "১৬:৯ (থাম্বনেইল)",
                        "1:1" to "১:১ (বর্গ)",
                        "9:16" to "৯:১৬ (শর্টস)",
                        "Original" to "মূল মাপ"
                    ).forEach { (aspectKey, label) ->
                        FilterChip(
                            selected = targetAspect == aspectKey,
                            onClick = { targetAspect = aspectKey },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = headline,
                    onValueChange = { headline = it },
                    label = { Text("থাম্বনেইলের বড় শিরোনাম (বাংলা / ইংরেজি)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = subtext,
                    onValueChange = { subtext = it },
                    label = { Text("ছোট ব্যাজ বা সাব-টাইটেল") },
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
                    Text("নতুন এডিটেড ছবি / থাম্বনেইল সেভ করুন")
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
    var format by remember { mutableStateOf("ইউটিউব শর্টস (৯:১৬)") }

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
        SectionHeader("এআই ভিডিও স্টুডিও", "ভিডিও তথ্য যাচাই, বাংলা স্ক্রিপ্ট ও ভয়েসওভার স্টুডিও")

        CyberGlassCard(accentColor = CyberAmber) {
            StatusPill(text = "বাহ্যিক ভিডিও জেনারেশন প্রোভাইডার তথ্য", color = CyberAmber)
            Spacer(Modifier.height(6.dp))
            Text(
                "স্বয়ংক্রিয় এআই ভিডিও রেন্ডার করতে চাইলে একটি আলাদা ভিডিও এপিআই কনফিগার করতে হবে; তবে বাংলা স্ক্রিপ্ট, শট প্ল্যান ও মায়াবতীর কণ্ঠে ভয়েসওভার এখনই সম্পূর্ণ সক্রিয় আছে।",
                style = MaterialTheme.typography.bodySmall
            )
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("লোকাল ভিডিও যাচাই (শর্টস / রিলস / ১৬:৯)")
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.VideoFile, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("গ্যালারি থেকে ভিডিও বাছুন")
            }
            videoInspection?.let { info ->
                Spacer(Modifier.height(8.dp))
                Text("রেজল্যুশন: ${info.width}x${info.height} • দৈর্ঘ্য: ${info.durationSeconds} সেকেন্ড", style = MaterialTheme.typography.bodyMedium)
                Text("ধরন: ${info.orientationLabel}", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
            }
        }

        CyberGlassCard(accentColor = CyberPurple) {
            SectionHeader("এআই ভিডিও স্ক্রিপ্ট ও বাংলা ভয়েসওভার")
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ইউটিউব শর্টস (৯:১৬)", "ইউটিউব ভিডিও (১৬:৯)", "ইনস্টাগ্রাম রিলস", "টিকটক ভার্টিক্যাল").forEach { fmt ->
                    FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("ভিডিওর বিষয় বা পণ্যের নাম লিখো...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.generateVideoNarrationScript(topic, format) },
                enabled = scriptState !is ActionUiState.Loading && topic.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("স্ক্রিপ্ট ও ভয়েসওভার তৈরি করুন") }

            when (val s = scriptState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    Text(s.data, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = { viewModel.voiceEngine.speak(s.data) }) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "ভয়েসওভার শুনুন")
                        Spacer(Modifier.width(6.dp))
                        Text("মায়াবতীর কণ্ঠে শুনুন")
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
            title = { Text("থাম্বনেইল আপলোড নিশ্চিত করুন") },
            text = { Text("${lastImageFile?.name} ছবিটি কি ইউটিউব ভিডিও আইডি '$targetVideoId'-তে আপলোড করতে চাও?") },
            confirmButton = {
                Button(onClick = {
                    confirmThumbUpload = false
                    viewModel.publishThumbnailToYouTube(oauthTokenInput, targetVideoId)
                }) { Text("আপলোড করুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmThumbUpload = false }) { Text("বাতিল") }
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
        SectionHeader("ইউটিউব ক্রিয়েটর স্টুডিও", "অফিসিয়াল YouTube Data API v3 এবং এআই গ্রোথ প্যাকেজ")

        CyberGlassCard(accentColor = Color(0xFFFF4D6D)) {
            SectionHeader("ইউটিউব চ্যানেল সংযোগ (OAuth 2.0)", badge = "ইউটিউব API", badgeColor = Color(0xFFFF4D6D))
            Spacer(Modifier.height(6.dp))
            Text(
                "তোমার ইউটিউব চ্যানেলের লাইভ সাবস্ক্রাইবার, ভিডিও তালিকা এবং থাম্বনেইল আপলোডের জন্য OAuth 2.0 Bearer Access Token দাও।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = oauthTokenInput,
                onValueChange = { oauthTokenInput = it },
                label = { Text("OAuth 2.0 অ্যাক্সেস টোকেন") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.connectYouTubeWithToken(oauthTokenInput) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("চ্যানেল ও ভিডিও তথ্য আনুন") }

            when (val ch = ytChannelState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
                is ActionUiState.Error -> Text(ch.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                is ActionUiState.Success -> {
                    Spacer(Modifier.height(8.dp))
                    Text("চ্যানেল: ${ch.data.title}", style = MaterialTheme.typography.titleMedium, color = NeonGreen)
                    Text(
                        "সাবস্ক্রাইবার: ${ch.data.subscriberCount} • ভিউ: ${ch.data.viewCount} • ভিডিও: ${ch.data.videoCount}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                else -> {}
            }

            if (ytVideos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("সাম্প্রতিক ভিডিওসমূহ:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                ytVideos.take(5).forEach { v ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(v.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { targetVideoId = v.videoId }) { Text("নির্বাচন") }
                    }
                }
            }

            if (lastImageFile != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetVideoId,
                    onValueChange = { targetVideoId = it },
                    label = { Text("থাম্বনেইল সেট করার জন্য ভিডিও আইডি") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { confirmThumbUpload = true },
                    enabled = oauthTokenInput.isNotBlank() && targetVideoId.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("সর্বশেষ থাম্বনেইল আপলোড করুন") }
            }

            if (!ytActionStatus.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(ytActionStatus!!, style = MaterialTheme.typography.bodySmall, color = NeonCyan)
            }
        }

        CyberGlassCard(accentColor = NeonCyan) {
            SectionHeader("এআই হুক, টাইটেল, বিবরণ ও ট্যাগ তৈরি", badge = "মায়াবতী SEO")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = topicInput,
                onValueChange = { topicInput = it },
                label = { Text("ভিডিওর বিষয় লিখো (বাংলা / ইংরেজি)...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.generateYouTubeCreatorPackage(topicInput) },
                enabled = ytGenState !is ActionUiState.Loading && topicInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = CyberObsidian),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("সম্পূর্ণ ইউটিউব SEO প্যাকেজ তৈরি করুন") }

            when (val res = ytGenState) {
                is ActionUiState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(12.dp))
                is ActionUiState.Error -> Text(res.message, color = MaterialTheme.colorScheme.error)
                is ActionUiState.Success -> {
                    val pkg = res.data
                    Spacer(Modifier.height(10.dp))
                    Text("শুরুর আকর্ষণীয় হুক:", style = MaterialTheme.typography.titleMedium, color = NeonGreen)
                    pkg.hooks.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                    Spacer(Modifier.height(8.dp))
                    Text("SEO টাইটেল:", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                    pkg.titles.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                    Spacer(Modifier.height(8.dp))
                    Text("ভিডিও বিবরণ:", style = MaterialTheme.typography.titleMedium, color = CyberPurple)
                    Text(pkg.description, style = MaterialTheme.typography.bodySmall)

                    Spacer(Modifier.height(8.dp))
                    Text("ট্যাগ: ${pkg.tags.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onGenerateThumbnailFromPrompt(pkg.thumbnailPrompt) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("ছবি স্টুডিওতে ১৬:৯ থাম্বনেইল বানান") }
                }
                else -> {}
            }
        }
    }
}
