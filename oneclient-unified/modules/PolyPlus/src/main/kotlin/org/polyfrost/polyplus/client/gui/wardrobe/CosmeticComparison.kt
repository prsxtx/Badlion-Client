@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)
package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.gui.preview.PlayerPreview
import org.polyfrost.polyplus.client.gui.preview.PreviewRotation
import org.polyfrost.polyplus.client.gui.preview.TitansStudioPose

/** Both previews have independent renderer entries and share only their camera rotation. */
@Composable
internal fun CosmeticComparison(a: Selection, b: Selection, choose: (Selection) -> Unit, back: () -> Unit) {
    val rotation = remember { PreviewRotation(FRONT_YAW_DEG) }
    val scene = remember { TitansStudioPose.Scene(TitansStudioPose.Motion.IDLE, 0) }
    val avatarA = remember(a) { TitansStudioPose.Avatar(a) }
    val avatarB = remember(b) { TitansStudioPose.Avatar(b) }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SocialText("Compare looks · drag either avatar to rotate both", fontSize = 16.sp)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                SocialText("A · pinned look", fontSize = 13.sp)
                PlayerPreview(Modifier.fillMaxWidth().weight(1f), previewKey = "badlion:comparison-a", autoSpin = false, live = true,
                    modelScale = .42f, rotation = rotation, studioAvatar = avatarA, studioScene = scene)
                TitansButton("Use A in preview") { choose(a) }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                SocialText("B · current preview", fontSize = 13.sp)
                PlayerPreview(Modifier.fillMaxWidth().weight(1f), previewKey = "badlion:comparison-b", autoSpin = false, live = true,
                    modelScale = .42f, rotation = rotation, studioAvatar = avatarB, studioScene = scene)
                TitansButton("Use B in preview") { choose(b) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TitansButton("Front") { rotation.yaw = FRONT_YAW_DEG; rotation.pitch = 0f }
            TitansButton("Back view") { rotation.yaw = BACK_YAW_DEG; rotation.pitch = 0f }
            TitansButton("Back to wardrobe", onClick = back)
        }
    }
}
