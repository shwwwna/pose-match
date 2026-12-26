package com.bysnstudio.posematch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.camera.Manual
import com.bysnstudio.posematch.camera.ManualLimits
import com.bysnstudio.posematch.camera.Metered
import com.bysnstudio.posematch.camera.WhiteBalance
import com.bysnstudio.posematch.camera.focusLabel
import com.bysnstudio.posematch.camera.nearestTo
import com.bysnstudio.posematch.camera.shutterLabel
import kotlin.math.roundToInt

enum class ProSetting(val title: Int) {
    Iso(R.string.pro_iso),
    Shutter(R.string.pro_shutter),
    Balance(R.string.pro_balance),
    Focus(R.string.pro_focus);

    fun isOffered(limits: ManualLimits) = when (this) {
        Iso, Shutter -> limits.canSetExposure
        Balance -> limits.whiteBalances.size > 1
        Focus -> limits.canSetFocus
    }

    fun isManual(manual: Manual) = when (this) {
        Iso, Shutter -> manual.setsExposure
        Balance -> manual.whiteBalance != WhiteBalance.Auto
        Focus -> manual.focus != null
    }

    fun automatic(manual: Manual) = when (this) {
        Iso, Shutter -> manual.copy(iso = null, shutter = null)
        Balance -> manual.copy(whiteBalance = WhiteBalance.Auto)
        Focus -> manual.copy(focus = null)
    }
}

/** Taking over ISO also fixes the shutter speed, and the other way round, starting from what the phone was using. */
fun Manual.withExposure(limits: ManualLimits, metered: Metered, iso: Int? = null, shutter: Long? = null) = copy(
    iso = iso ?: this.iso ?: limits.isos.minBy { kotlin.math.abs(it - metered.iso) },
    shutter = shutter ?: this.shutter ?: limits.shutters.nearestTo(metered.shutter),
)

/** One button per setting, showing its current value. Pink means you set it, not the phone. */
@Composable
fun ProRow(model: PoseMatchModel, active: ProSetting?, onPick: (ProSetting) -> Unit) = Row(
    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(6.dp),
) {
    val camera = model.camera
    for (setting in ProSetting.entries.filter { it.isOffered(camera.limits) }) {
        val manual = setting.isManual(model.manual)
        val open = setting == active
        val value = when (setting) {
            ProSetting.Iso -> (model.manual.iso ?: camera.metered.iso).let { if (it > 0) "$it" else "–" }
            ProSetting.Shutter -> shutterLabel(model.manual.shutter ?: camera.metered.shutter)
            ProSetting.Balance -> stringResource(model.manual.whiteBalance.title)
            ProSetting.Focus -> focusLabel(model.manual.focus ?: camera.metered.focus, camera.limits.nearestFocus, camera.limits.focusInMeters)
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                .background(if (open) Cream else Slab)
                .clickable(role = Role.Button) { onPick(setting) },
            Arrangement.Center,
            Alignment.CenterHorizontally,
        ) {
            Text(stringResource(setting.title), color = if (open) Ink else Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(
                value, color = if (open) Ink else if (manual) CameraPink else Cream,
                style = MaterialTheme.typography.labelMedium, maxLines = 1,
            )
        }
    }
}

@Composable
fun ProSlider(model: PoseMatchModel, setting: ProSetting) = Row(
    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val limits = model.camera.limits
    val metered = model.camera.metered
    val manual = model.manual
    if (setting == ProSetting.Balance) {
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            for (balance in limits.whiteBalances) {
                val on = balance == manual.whiteBalance
                Box(
                    Modifier.fillMaxHeight().clip(CircleShape)
                        .selectable(on, role = Role.RadioButton) { model.tune(manual.copy(whiteBalance = balance)) },
                    Alignment.Center,
                ) {
                    Tag(stringResource(balance.title), if (on) CameraPink else Ink, content = if (on) Ink else Cream)
                }
            }
        }
        return@Row
    }

    val automatic = !setting.isManual(manual)
    Box(
        Modifier.fillMaxHeight().clip(CircleShape)
            .selectable(automatic, role = Role.RadioButton) { model.tune(setting.automatic(manual)) },
        Alignment.Center,
    ) {
        Tag(stringResource(R.string.auto), if (automatic) CameraPink else Slab, content = if (automatic) Ink else Cream)
    }
    val label = stringResource(setting.title)
    when (setting) {
        ProSetting.Iso -> {
            val now = manual.withExposure(limits, metered)
            Bar(label, limits.isos.indexOf(now.iso).toFloat(), 0f..limits.isos.lastIndex.toFloat(), CameraPink, Modifier.weight(1f)) {
                model.tune(manual.withExposure(limits, metered, iso = limits.isos[it.roundToInt()]))
            }
        }
        ProSetting.Shutter -> {
            val now = manual.withExposure(limits, metered)
            Bar(label, limits.shutters.indexOf(now.shutter).toFloat(), 0f..limits.shutters.lastIndex.toFloat(), CameraPink, Modifier.weight(1f)) {
                model.tune(manual.withExposure(limits, metered, shutter = limits.shutters[it.roundToInt()]))
            }
        }
        // Left is near and right is far. The range is negated because diopters grow as things get closer.
        ProSetting.Focus -> Bar(
            label, -(manual.focus ?: metered.focus).coerceIn(0f, limits.nearestFocus), -limits.nearestFocus..0f, CameraPink, Modifier.weight(1f),
        ) { model.tune(manual.copy(focus = -it)) }
        ProSetting.Balance -> Unit
    }
}

private val WhiteBalance.title
    get() = when (this) {
        WhiteBalance.Auto -> R.string.auto
        WhiteBalance.Daylight -> R.string.balance_daylight
        WhiteBalance.Cloudy -> R.string.balance_cloudy
        WhiteBalance.Shade -> R.string.balance_shade
        WhiteBalance.Bulb -> R.string.balance_bulb
        WhiteBalance.Fluorescent -> R.string.balance_fluorescent
    }
