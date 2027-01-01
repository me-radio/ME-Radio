package org.onedroid.radiowave.presentation.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.onedroid.radiowave.app.theme.extraSmall
import org.onedroid.radiowave.app.theme.thin
import radiowave.composeapp.generated.resources.Res
import radiowave.composeapp.generated.resources.ic_bookmark
import radiowave.composeapp.generated.resources.ic_bookmark_border
import radiowave.composeapp.generated.resources.ic_internet
import radiowave.composeapp.generated.resources.ic_share
import radiowave.composeapp.generated.resources.save
import radiowave.composeapp.generated.resources.saved
import radiowave.composeapp.generated.resources.share
import radiowave.composeapp.generated.resources.webpage

@Composable
fun RadioActionButtons(
    isSaved: Boolean,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onWebpageClick: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Button(
                modifier = Modifier.padding(horizontal = thin).then(
                    if (isSaved) Modifier.width(120.dp) else Modifier.width(110.dp)
                ),
                onClick = {
                    onSaveClick()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD8B46C), contentColor = Color(0xFF142039))
            ) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = if (isSaved) painterResource(Res.drawable.ic_bookmark) else painterResource(
                        Res.drawable.ic_bookmark_border
                    ),
                    contentDescription = stringResource(if (isSaved) Res.string.saved else Res.string.save)
                )
                Spacer(modifier = Modifier.width(extraSmall))
                Text(
                    text = if (isSaved) "Saved" else "Save"
                )
            }
        }

        item {
            Button(
                modifier = Modifier.padding(horizontal = thin).width(115.dp),
                onClick = {
                    onShareClick()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD8B46C), contentColor = Color(0xFF142039))
            ) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(Res.drawable.ic_share),
                    contentDescription = stringResource(Res.string.share)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(text = "Share")
            }
        }

        item {
            Button(
                modifier = Modifier.padding(horizontal = thin).width(145.dp),
                onClick = {
                    onWebpageClick()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD8B46C), contentColor = Color(0xFF142039))
            ) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(Res.drawable.ic_internet),
                    contentDescription = stringResource(Res.string.webpage)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Webpage")
            }
        }
    }
}