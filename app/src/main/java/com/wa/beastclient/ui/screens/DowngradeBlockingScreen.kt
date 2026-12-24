package com.wa.beastclient.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * Shown instead of the app when the database on this phone was written by a newer build.
 *
 * Nothing has been deleted and nothing will be: the file is left exactly as it is, because the
 * chats in it are the thing worth protecting. The way out is to install the newer build again,
 * which is what the person who downgraded can do.
 */
@Composable
fun DowngradeBlockingScreen(storedVersion: Int, buildVersion: Int) {
    val colors = LocalWaColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.appSurface)
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = appString(R.string.db_downgrade_title),
                color = colors.textPrimary,
                fontSize = WuppTextSize.Headline,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = appString(R.string.db_downgrade_body),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Body,
                textAlign = TextAlign.Center
            )
            Text(
                text = appString(R.string.db_downgrade_versions, storedVersion, buildVersion),
                color = colors.textSecondary.copy(alpha = 0.7f),
                fontSize = WuppTextSize.Label,
                textAlign = TextAlign.Center
            )
        }
    }
}
