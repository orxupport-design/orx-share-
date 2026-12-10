package com.orx.share.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orx.share.R

/** A short 3-page welcome guide, shown the first time and again from Settings. */
@Composable
fun OnboardingDialog(onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val last = 2
    val icons = listOf(Icons.Rounded.Bolt, Icons.Rounded.Shield, Icons.Rounded.PhoneAndroid)
    val titles = listOf(R.string.onb_title_1, R.string.onb_title_2, R.string.onb_title_3)
    val bodies = listOf(R.string.onb_body_1, R.string.onb_body_2, R.string.onb_body_3)

    Dialog(onDismissRequest = onFinish, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (page < last) {
                        TextButton(onClick = onFinish) {
                            Text(stringResource(R.string.onb_skip), color = OrxMuted)
                        }
                    } else {
                        Spacer(Modifier.height(48.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                OrxLogo(size = 96.dp)
                Spacer(Modifier.height(24.dp))
                Icon(icons[page], contentDescription = null, tint = OrxCyan, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(titles[page]),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(bodies[page]),
                    color = OrxMuted,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                )
                if (page == last) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.onb_permissions),
                        color = OrxMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.weight(1f))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(last + 1) { i ->
                        Box(
                            Modifier
                                .size(if (i == page) 10.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (i == page) OrxViolet else OrxMuted)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { if (page < last) page += 1 else onFinish() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrxViolet, contentColor = Color.White),
                ) {
                    Text(stringResource(if (page < last) R.string.onb_next else R.string.onb_start))
                }
            }
        }
    }
}
