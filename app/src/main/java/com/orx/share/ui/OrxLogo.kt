package com.orx.share.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orx.share.R

/** The JISR logo (the picture the owner chose): two ribbons crossing like a bridge. */
@Composable
fun OrxLogo(size: Dp = 96.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.jisr_logo),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

/** The Jisr Web logo: the same logo with a small green shield (ad blocking) in the corner. */
@Composable
fun WebLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.BottomEnd) {
        Image(
            painter = painterResource(R.drawable.jisr_logo),
            contentDescription = null,
            modifier = Modifier.size(size),
        )
        Icon(
            Icons.Rounded.Shield,
            contentDescription = null,
            tint = Color(0xFF22C55E),
            modifier = Modifier.size(size * 0.36f),
        )
    }
}
