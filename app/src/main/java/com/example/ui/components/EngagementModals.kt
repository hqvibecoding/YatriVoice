package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.TimeUtils
import com.example.data.repository.AudioShareHelper
import com.example.data.repository.ShareMetricsSummary
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.CommunityPost
import com.example.domain.model.ShareActionType

@Composable
fun RepostQuoteDialog(
    post: CommunityPost,
    alreadyReposted: Boolean,
    onRepost: (String) -> Unit,
    onRemoveRepost: () -> Unit,
    onDismiss: () -> Unit
) {
    var commentary by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (alreadyReposted) "Manage Repost" else "Repost to Same Audience")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reposts stay strictly inside ${post.audiencePartitionKey}. Audio & photos are referenced without duplication.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Original by ${post.authorName} • ${TimeUtils.formatIstDateTime(post.createdAt)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = post.transcript.ifBlank { post.textContent }.take(180),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!alreadyReposted) {
                    OutlinedTextField(
                        value = commentary,
                        onValueChange = { commentary = it.take(1000) },
                        label = { Text("Add quote commentary (optional)") },
                        placeholder = { Text("Add coach context or helpful update...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repost_commentary_input")
                    )
                }
            }
        },
        confirmButton = {
            if (alreadyReposted) {
                Button(
                    onClick = {
                        onRemoveRepost()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("remove_repost_confirm_btn")
                ) {
                    Text("Remove Repost")
                }
            } else {
                Button(
                    onClick = {
                        onRepost(commentary)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("confirm_repost_btn")
                ) {
                    Text(if (commentary.isBlank()) "Repost" else "Quote Repost")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareOptionsSheet(
    post: CommunityPost,
    referencedMediaPost: CommunityPost?,
    metrics: ShareMetricsSummary,
    onTrackShare: (ShareActionType) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val effectivePost = remember(post, referencedMediaPost) {
        if (post.isRepost && post.audioBase64.isBlank() && referencedMediaPost != null) {
            post.copy(audioBase64 = referencedMediaPost.audioBase64)
        } else {
            post
        }
    }
    val hasAudio = effectivePost.audioBase64.isNotBlank()
    val deepLink = "yatrivoice://post/${effectivePost.id}"
    val shareSummary = buildControlledShareText(effectivePost, deepLink)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Share Passenger Update", style = MaterialTheme.typography.titleLarge)

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Attributed Preview (${effectivePost.authorName})",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = shareSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4
                    )
                }
            }

            // Metrics summary with clear definitions
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Shares initiated: ${metrics.initiations}", style = MaterialTheme.typography.labelMedium)
                        Text("Links copied: ${metrics.copies}", style = MaterialTheme.typography.labelMedium)
                        Text("Link opens: ${metrics.linkOpens}", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        text = "Tracks share-sheet launches, link copies, and verified in-app link opens. External app completion is not claimed without confirmation, and shared links never bypass train/platform permissions.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    onTrackShare(ShareActionType.SHARE_INITIATED)
                    launchTextSharesheet(context, effectivePost.category, shareSummary)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_sheet_launch_btn")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share via WhatsApp, Telegram, Instagram & More")
            }

            if (hasAudio) {
                OutlinedButton(
                    onClick = {
                        onTrackShare(ShareActionType.SHARE_INITIATED)
                        val audioUri = AudioShareHelper.writeTempShareAudioFile(
                            context = context,
                            postId = effectivePost.id,
                            audioBase64 = effectivePost.audioBase64
                        )
                        if (audioUri != null) {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "audio/mp4"
                                putExtra(Intent.EXTRA_STREAM, audioUri)
                                putExtra(Intent.EXTRA_TEXT, shareSummary)
                                putExtra(Intent.EXTRA_SUBJECT, "YatriVoice Voice Note")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share voice clip & transcript"))
                        } else {
                            launchTextSharesheet(context, effectivePost.category, shareSummary)
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_audio_file_btn")
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Voice Audio (.m4a) + Transcript")
                }
            }

            OutlinedButton(
                onClick = {
                    onTrackShare(ShareActionType.LINK_COPIED)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("YatriVoice Post Link", deepLink))
                    Toast.makeText(context, "Post link copied", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_copy_link_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Copy Protected Post Link")
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

private fun launchTextSharesheet(context: Context, category: String, body: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "YatriVoice: $category")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(intent, "Share YatriVoice update"))
}

private fun buildControlledShareText(post: CommunityPost, deepLink: String): String {
    val snippet = post.transcript.ifBlank { post.textContent }.take(180)
    return buildString {
        append("YatriVoice • ${post.category} by ${post.authorName}\n")
        append("Posted ${TimeUtils.formatIstDateTime(post.createdAt)} • Scope ${post.audiencePartitionKey}\n")
        if (post.repostCommentary.isNotBlank()) {
            append("Note: \"${post.repostCommentary.take(120)}\"\n")
        }
        if (snippet.isNotBlank()) {
            append("\"$snippet\"\n")
        }
        append("Protected link (active train/platform members only): $deepLink")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSelectorSheet(
    selectedCode: String,
    initialTab: Int = 0,
    onSelectLanguage: (TranslationLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember(initialTab) { mutableIntStateOf(initialTab) } // 0=All, 1=Indian Local, 2=Global
    val capability = TranslationCapabilityRegistry.currentCapability()

    val filteredLanguages = remember(searchQuery, filterTab) {
        val q = searchQuery.trim().lowercase()
        TranslationCapabilityRegistry.ALL_LANGUAGES.filter { lang ->
            val matchesScope = when (filterTab) {
                1 -> lang.isIndianLanguage
                2 -> !lang.isIndianLanguage
                else -> true
            }
            val matchesQuery = q.isBlank() ||
                lang.displayName.lowercase().contains(q) ||
                lang.nativeLabel.lowercase().contains(q) ||
                lang.code.lowercase().contains(q)
            matchesScope && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Choose Translation Language", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Understands Hinglish & rail context • Provider ${capability.providerVersion}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Indian local or global languages...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("language_search_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterTab == 0,
                    onClick = { filterTab = 0 },
                    label = { Text("All (${TranslationCapabilityRegistry.ALL_LANGUAGES.size})") }
                )
                FilterChip(
                    selected = filterTab == 1,
                    onClick = { filterTab = 1 },
                    label = { Text("Indian Local (${TranslationCapabilityRegistry.INDIAN_LOCAL_LANGUAGES.size})") }
                )
                FilterChip(
                    selected = filterTab == 2,
                    onClick = { filterTab = 2 },
                    label = { Text("Global (${TranslationCapabilityRegistry.GLOBAL_LANGUAGES.size})") }
                )
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 360.dp)
            ) {
                items(filteredLanguages, key = { it.code }) { lang ->
                    val isSelected = lang.code.equals(selectedCode, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectLanguage(lang)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                            .testTag("lang_option_${lang.code}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${lang.displayName} (${lang.nativeLabel})",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = if (lang.isIndianLanguage) "Indian Local • ${lang.code.uppercase()}" else "Global • ${lang.code.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun ReportPostDialog(
    onSubmitReason: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val suggestions = remember {
        listOf(
            "Spam or misleading update",
            "Wrong train or station info",
            "Harassment or abusive language",
            "Inappropriate photo or audio"
        )
    }
    var selectedReason by remember { mutableStateOf(suggestions.first()) }
    var customReason by remember { mutableStateOf("") }
    val isOtherSelected = selectedReason == "Other"
    val finalReason = if (isOtherSelected) customReason.trim() else selectedReason

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Report Post")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Select what is wrong with this post or describe another issue:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                suggestions.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReason = reason }
                            .padding(vertical = 4.dp)
                            .testTag("report_option_${reason.take(12).lowercase().replace(" ", "_")}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedReason = "Other" }
                        .padding(vertical = 4.dp)
                        .testTag("report_option_other"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isOtherSelected,
                        onClick = { selectedReason = "Other" }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Other", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                if (isOtherSelected) {
                    OutlinedTextField(
                        value = customReason,
                        onValueChange = { customReason = it.take(300) },
                        label = { Text("Describe the issue") },
                        placeholder = { Text("Tell us why you are reporting this post...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_other_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (finalReason.isNotBlank()) {
                        onSubmitReason(finalReason)
                    }
                },
                enabled = finalReason.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("submit_report_btn")
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
