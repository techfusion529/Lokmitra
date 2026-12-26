package com.techfusion.lokmitra.core.design.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.R

@Composable
fun LokMitraAppIconImage(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    Image(
        painter = painterResource(id = R.drawable.lokmitra_app_icon),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
    )
}

/**
 * Renders the transparent LokMitra logo without any box background, automatically selecting
 * the dark-surface variant (`lokmitra_banner_logo_on_dark`) when rendered over navy/dark surfaces.
 */
@Composable
fun LokMitraBannerLogoImage(
    modifier: Modifier = Modifier,
    bannerHeight: Dp = 64.dp,
    isDarkSurface: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    contentAlignment: Alignment = Alignment.Center
) {
    val logoRes = if (isDarkSurface) {
        R.drawable.lokmitra_banner_logo_on_dark
    } else {
        R.drawable.lokmitra_banner_logo
    }

    Image(
        painter = painterResource(id = logoRes),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        alignment = contentAlignment,
        modifier = modifier.height(bannerHeight)
    )
}
