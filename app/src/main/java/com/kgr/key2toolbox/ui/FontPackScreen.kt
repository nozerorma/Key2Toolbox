package com.kgr.key2toolbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kgr.key2toolbox.R
import com.kgr.key2toolbox.modules.FontPackController
import com.kgr.key2toolbox.modules.FontPackPatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FontPackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<FontPackController.State?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch(Dispatchers.IO) { state = FontPackController.state() }
    }

    fun run(message: (FontPackController.Result) -> String, action: () -> FontPackController.Result) {
        busy = true
        scope.launch(Dispatchers.IO) {
            val result = action()
            val fresh = FontPackController.state()
            withContext(Dispatchers.Main) {
                state = fresh
                statusMessage = message(result)
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { state = FontPackController.state() } }

    ScreenScaffold(title = Screen.FontPack.title, onBack = onBack) {
        val s = state
        if (s == null) {
            Text(stringResource(R.string.generic_checking))
            return@ScreenScaffold
        }

        Text(
            stringResource(
                when {
                    s.pendingReboot -> R.string.font_pack_state_pending
                    s.mounted -> R.string.font_pack_state_active
                    s.installed -> R.string.font_pack_state_disabled
                    else -> R.string.font_pack_state_off
                }
            )
        )

        Text(stringResource(R.string.font_pack_folder, FontPackController.SOURCE_DIR), style = MaterialTheme.typography.bodySmall)
        Text(
            stringResource(R.string.font_pack_found, s.found.size, FontPackPatcher.ALL_FILES.size),
            style = MaterialTheme.typography.bodySmall
        )
        if (s.missingRequired.isNotEmpty()) {
            Text(
                stringResource(R.string.font_pack_missing, s.missingRequired.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.generic_enabled))
            Switch(
                checked = s.enabled,
                enabled = !busy && s.installed,
                onCheckedChange = { on ->
                    run({ r -> if (r.ok) context.getString(R.string.font_pack_status_toggled) else context.getString(R.string.font_pack_status_error, r.detail) }) {
                        FontPackController.setEnabled(on)
                    }
                }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier) {
            Button(
                enabled = !busy && s.missingRequired.isEmpty(),
                onClick = {
                    run({ r ->
                        if (r.ok) context.getString(R.string.font_pack_status_applied)
                        else context.getString(R.string.font_pack_status_error, r.detail)
                    }) { FontPackController.install(context) }
                }
            ) { Text(stringResource(R.string.font_pack_apply)) }
            OutlinedButton(
                enabled = !busy && s.installed,
                onClick = {
                    run({ r ->
                        if (r.ok) context.getString(R.string.font_pack_status_removed)
                        else context.getString(R.string.font_pack_status_error, r.detail)
                    }) { FontPackController.uninstall() }
                }
            ) { Text(stringResource(R.string.font_pack_remove)) }
            OutlinedButton(enabled = !busy, onClick = { refresh() }) { Text(stringResource(R.string.generic_refresh)) }
        }

        statusMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        DescriptionDivider()
        Text(stringResource(R.string.desc_font_pack), style = MaterialTheme.typography.bodySmall)
    }
}
