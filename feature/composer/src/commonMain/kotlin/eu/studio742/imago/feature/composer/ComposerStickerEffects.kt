package eu.studio742.imago.feature.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.composition.DEFAULT_STICKER_SMOOTHNESS
import eu.studio742.imago.core.designsystem.i18n.uiText
import eu.studio742.imago.feature.composer.resources.Res
import eu.studio742.imago.feature.composer.resources.composer_outline_color
import eu.studio742.imago.feature.composer.resources.composer_sticker_glow
import eu.studio742.imago.feature.composer.resources.composer_sticker_glow_color
import eu.studio742.imago.feature.composer.resources.composer_sticker_glow_strength
import eu.studio742.imago.feature.composer.resources.composer_sticker_outline_width
import eu.studio742.imago.feature.composer.resources.composer_sticker_shadow_blur
import eu.studio742.imago.feature.composer.resources.composer_sticker_shadow_color
import eu.studio742.imago.feature.composer.resources.composer_sticker_shadow_direction
import eu.studio742.imago.feature.composer.resources.composer_sticker_shadow_distance
import eu.studio742.imago.feature.composer.resources.composer_sticker_smoothness
import org.jetbrains.compose.resources.stringResource

/**
 * A sticker's effects: outline, shadow and glow, which follow the photo's transparency. Each group's
 * fine-tuning only shows once the group is on, so a photo with none is a short panel.
 */
@Composable
internal fun StickerEffectsControls(
    photo: CompositionElement.Photo,
    actions: ComposerEditorViewModel,
    rail: Boolean,
    onPickColor: (PendingColor) -> Unit,
) {
    val effects = photo.sticker
    val chrome = inspectorChromeAlpha(rail)
    Column(Modifier.testTag("composer-sticker-effects")) {
        InspectorSlider(stringResource(Res.string.composer_sticker_outline_width), effects.outlineWidth, 0f..MAX_STICKER_OUTLINE, 0f, actions, actions::setStickerOutline)
        if (effects.outlineWidth > 0f) {
            // Only the outline: the glow is a blur already, and starts from the silhouette with its outline.
            InspectorSlider(stringResource(Res.string.composer_sticker_smoothness), effects.smoothness, 0f..1f, DEFAULT_STICKER_SMOOTHNESS, actions, actions::setStickerSmoothness)
        }
        InspectorSlider(stringResource(Res.string.composer_sticker_shadow_blur), effects.shadowRadius, 0f..MAX_STICKER_BLUR, 0f, actions, actions::setStickerShadow)
        InspectorSlider(stringResource(Res.string.composer_sticker_shadow_distance), effects.shadowDistance, 0f..MAX_STICKER_SHADOW_DISTANCE, 0f, actions, actions::setStickerShadowDistance)
        if (effects.shadowDistance > 0f) {
            InspectorSlider(stringResource(Res.string.composer_sticker_shadow_direction), effects.shadowAngleDegrees, 0f..360f, 90f, actions, actions::setStickerShadowDirection)
        }
        InspectorSlider(stringResource(Res.string.composer_sticker_glow), effects.glowRadius, 0f..MAX_STICKER_BLUR, 0f, actions, actions::setStickerGlow)
        if (effects.glowRadius > 0f) {
            InspectorSlider(stringResource(Res.string.composer_sticker_glow_strength), effects.glowStrength, MIN_STICKER_GLOW_STRENGTH..MAX_STICKER_GLOW_STRENGTH, 1f, actions, actions::setStickerGlowStrength)
        }
        val shadowOn = effects.shadowRadius > 0f || effects.shadowDistance > 0f
        if (effects.outlineWidth > 0f || shadowOn || effects.glowRadius > 0f) {
            ComposerToolRow(Modifier.fillMaxWidth().alpha(chrome), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (effects.outlineWidth > 0f) ToolButton(stringResource(Res.string.composer_outline_color), Icons.Outlined.Colorize) {
                    onPickColor(PendingColor(uiText(Res.string.composer_outline_color), effects.outlineArgb, actions::setStickerOutlineColor))
                }
                if (shadowOn) ToolButton(stringResource(Res.string.composer_sticker_shadow_color), Icons.Outlined.Colorize) {
                    onPickColor(PendingColor(uiText(Res.string.composer_sticker_shadow_color), effects.shadowArgb, actions::setStickerShadowColor))
                }
                if (effects.glowRadius > 0f) ToolButton(stringResource(Res.string.composer_sticker_glow_color), Icons.Outlined.Colorize) {
                    onPickColor(PendingColor(uiText(Res.string.composer_sticker_glow_color), effects.glowArgb, actions::setStickerGlowColor))
                }
            }
        }
    }
}
