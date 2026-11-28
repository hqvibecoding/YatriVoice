package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.TimeUtils
import com.example.domain.model.CommunityPost

@Composable
fun SharePreviewDialog(
    postId: String,
    result: Result<CommunityPost?>?,
    onOpenThread: (CommunityPost) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val allowed = result?.getOrNull() != null
                Icon(
                    imageVector = if (allowed) Icons.Default.VerifiedUser else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (allowed) "Shared Post Preview" else "Audience Access Check",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            when {
                result == null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Text("Verifying train/platform permission for post $postId...")
                    }
                }
                result.isFailure -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "This shared link belongs to a specific train journey, coach, or station platform you are not currently checked into.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "YatriVoice enforces strict server-side audience isolation so private railway updates stay within their intended community.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                result.getOrNull() == null -> {
                    Text(
                        text = "This post could not be found or has been removed.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                else -> {
                    val post = result.getOrThrow()!!
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "${post.category} • ${post.status} • ${TimeUtils.formatIstDateTime(post.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = post.transcript.ifBlank { post.textContent },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            val post = result?.getOrNull()
            if (post != null) {
                Button(onClick = {
                    onDismiss()
                    onOpenThread(post)
                }) {
                    Text("Open Thread")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            if (result?.getOrNull() != null) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
