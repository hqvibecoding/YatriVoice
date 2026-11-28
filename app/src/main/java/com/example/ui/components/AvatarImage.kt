package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.rememberDecodedBase64Bitmap

@Composable
fun AvatarImage(
    photoUrl: String,
    displayName: String,
    size: Dp = 40.dp,
    initialTextStyle: TextStyle = MaterialTheme.typography.titleMedium,
    modifier: Modifier = Modifier
) {
    val cleanUrl = photoUrl.trim()
    val isDataUri = cleanUrl.startsWith("data:image/", ignoreCase = true) && cleanUrl.contains("base64,")
    val dataUriBitmap = if (isDataUri) {
        rememberDecodedBase64Bitmap(rawOrDataUri = cleanUrl, maxDimPx = 192)
    } else {
        null
    }

    val sizedModifier = modifier
        .size(size)
        .clip(CircleShape)

    when {
        dataUriBitmap != null -> {
            Image(
                bitmap = dataUriBitmap,
                contentDescription = "$displayName profile photo",
                modifier = sizedModifier,
                contentScale = ContentScale.Crop
            )
        }
        cleanUrl.isNotBlank() && !cleanUrl.startsWith("data:image/", ignoreCase = true) -> {
            AsyncImage(
                model = cleanUrl,
                contentDescription = "$displayName profile photo",
                modifier = sizedModifier,
                contentScale = ContentScale.Crop
            )
        }
        else -> {
            Box(
                modifier = sizedModifier.background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayName.trim().ifBlank { "Y" }.take(1).uppercase(),
                    style = initialTextStyle,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
