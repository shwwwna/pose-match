package com.bysnstudio.posematch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.R

/** Android stops showing its own question after two refusals. From then on, only Settings can turn access on. */
@Composable
fun PermissionScreen(refused: Boolean, onAllow: () -> Unit, onSettings: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Ink).safeDrawingPadding().padding(24.dp),
    Arrangement.spacedBy(16.dp, Alignment.Bottom),
) {
    Text(stringResource(R.string.permission_title), color = PoseYellow, style = MaterialTheme.typography.headlineMedium)
    Text(
        stringResource(if (refused) R.string.permission_settings_body else R.string.permission_body),
        color = Cream, style = MaterialTheme.typography.bodyLarge,
    )
    WideButton(
        stringResource(if (refused) R.string.permission_settings else R.string.permission_allow),
        if (refused) onSettings else onAllow,
        Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}
