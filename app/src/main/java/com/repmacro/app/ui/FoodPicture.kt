package com.repmacro.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.repmacro.app.App
import com.repmacro.app.R
import com.repmacro.app.data.Pictures

/** A food's picture, or a fork and knife while there is none. The food's name stands next to it, so it needs no description. */
@Composable
fun FoodPicture(image: String?, size: Dp, modifier: Modifier = Modifier) {
    val pictures = (LocalContext.current.applicationContext as App).pictures
    var shown: Bitmap? by remember(image) { mutableStateOf(pictures.ready(image)) }
    LaunchedEffect(image) { if (shown == null) shown = pictures.load(image) }
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 4)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = shown
        if (bitmap == null) Icon(painterResource(R.drawable.ic_food), null, Modifier.size(size * .42f), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f))
        // Packages keep their whole front, on white like most of their photos. Foods fill the square.
        else if (image!!.startsWith(Pictures.BUNDLED)) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().background(Color.White), contentScale = ContentScale.Fit)
    }
}
