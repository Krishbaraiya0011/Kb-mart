package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.ImageUtils
import com.example.data.PresetImages

@Composable
fun ProductImage(
    imageUrl: String,
    contentDescription: String = stringResource(R.string.cd_product_image),
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val presetRes = when (imageUrl) {
        PresetImages.KURTI -> R.drawable.img_prod_kurti
        PresetImages.SAREE -> R.drawable.img_prod_saree
        PresetImages.ACCESSORIES -> R.drawable.img_prod_accessories
        else -> null
    }

    when {
        presetRes != null -> {
            Image(
                painter = painterResource(id = presetRes),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier,
            )
        }
        imageUrl.startsWith("data:image/") -> {
            val bitmap = remember(imageUrl) { ImageUtils.decodeDataUri(imageUrl) }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier,
                )
            } else {
                ProductImageFallback(modifier = modifier)
            }
        }
        imageUrl.startsWith("http://") || imageUrl.startsWith("https://") -> {
            SubcomposeAsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier,
                loading = { ProductImageFallback(modifier = Modifier.fillMaxSize()) },
                error = { ProductImageFallback(modifier = Modifier.fillMaxSize()) },
            )
        }
        else -> {
            ProductImageFallback(modifier = modifier)
        }
    }
}

@Composable
private fun ProductImageFallback(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.ShoppingBag,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(36.dp),
        )
    }
}
