/*
 * Adapted from Kyant0/AndroidLiquidGlass (InteractiveHighlight), Copyright 2025 Kyant.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package sh.kettu.android.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Fingertip-tracking radial specular glow + elastic spring press/drag state for Liquid Glass controls.
 *
 * All animated values are read strictly in Draw / GraphicsLayer phases for zero per-frame recomposition.
 * Uses [PointerEventPass.Initial] non-consuming observation so click/drag children continue to work untouched.
 */
@Stable
class InteractiveGlassHighlight(
    private val animationScope: CoroutineScope,
    private val positionTransform: (size: Size, rawOffset: Offset) -> Offset = { _, offset -> offset },
) {
    private val pressSpec = spring(dampingRatio = 0.56f, stiffness = 360f, visibilityThreshold = 0.001f)
    private val positionSpec = spring(dampingRatio = 0.62f, stiffness = 420f, visibilityThreshold = Offset.VisibilityThreshold)

    private val pressAnim = Animatable(0f, 0.001f)
    private val positionAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private var startPosition = Offset.Zero

    val pressProgress: Float get() = pressAnim.value
    val dragOffset: Offset get() = positionAnim.value - startPosition

    private val runtimeShader: RuntimeShader? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(InteractiveTouchHighlightShaderString)
        } else {
            null
        }

    fun onPressStart(position: Offset) {
        startPosition = position
        animationScope.launch {
            launch { pressAnim.animateTo(1f, pressSpec) }
            launch { positionAnim.snapTo(position) }
        }
    }

    fun onDragMove(position: Offset) {
        animationScope.launch { positionAnim.snapTo(position) }
    }

    fun onPressEnd() {
        animationScope.launch {
            launch { pressAnim.animateTo(0f, pressSpec) }
            launch { positionAnim.animateTo(startPosition, positionSpec) }
        }
    }

    /** Draw-phase luminous fingertip bloom (reads Animatable values only during draw). */
    fun drawOverlayModifier(isDark: Boolean): Modifier = Modifier.drawWithContent {
        drawContent()
        val progress = pressAnim.value
        if (progress <= 0.002f || !size.isSpecified || size.width <= 1f || size.height <= 1f) return@drawWithContent

        val baseFillAlpha = if (isDark) 0.07f else 0.10f
        val bloomAlpha = if (isDark) 0.20f else 0.30f
        val blend = if (isDark) BlendMode.Plus else BlendMode.SrcOver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
            drawRect(Color.White.copy(alpha = baseFillAlpha * progress), blendMode = blend)
            val resolved = positionTransform(size, positionAnim.value)
            runtimeShader.apply {
                setFloatUniform("size", size.width, size.height)
                setColorUniform("color", Color.White.copy(alpha = bloomAlpha * progress).toArgb())
                setFloatUniform("radius", size.minDimension * 1.45f)
                setFloatUniform(
                    "position",
                    resolved.x.fastCoerceIn(0f, size.width),
                    resolved.y.fastCoerceIn(0f, size.height),
                )
            }
            drawRect(ShaderBrush(runtimeShader), blendMode = blend)
        } else {
            drawRect(Color.White.copy(alpha = (baseFillAlpha + bloomAlpha * 0.45f) * progress), blendMode = blend)
        }
    }

    /** Non-consuming pointer observer so clicks and drags inside the control still fire normally. */
    val pointerObserverModifier: Modifier = Modifier.pointerInput(animationScope) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            onPressStart(down.position)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    onPressEnd()
                    break
                }
                onDragMove(change.position)
            }
        }
    }

    /** Subtle jelly stretch / tilt layer block for circular & capsule liquid glass buttons. */
    fun jellyLayerBlock(maxLiftDp: Float = 3.5f): GraphicsLayerScope.() -> Unit = {
        val progress = pressAnim.value
        if (progress > 0.001f && size.width > 1f && size.height > 1f) {
            val scale = lerp(1f, 1f + maxLiftDp.dp.toPx() / size.height, progress)
            val maxOffset = size.minDimension
            val delta = dragOffset
            translationX = maxOffset * tanh(0.045f * delta.x / maxOffset)
            translationY = maxOffset * tanh(0.045f * delta.y / maxOffset)

            val maxDragScale = maxLiftDp.dp.toPx() / size.height
            val angle = atan2(delta.y, delta.x)
            scaleX = scale + maxDragScale * abs(cos(angle) * delta.x / size.maxDimension) *
                (size.width / size.height).fastCoerceAtMost(1f)
            scaleY = scale + maxDragScale * abs(sin(angle) * delta.y / size.maxDimension) *
                (size.height / size.width).fastCoerceAtMost(1f)
        }
    }
}

@Composable
fun rememberInteractiveGlassHighlight(
    positionTransform: (size: Size, rawOffset: Offset) -> Offset = { _, offset -> offset },
): InteractiveGlassHighlight {
    val scope = rememberCoroutineScope()
    return remember(scope, positionTransform) {
        InteractiveGlassHighlight(animationScope = scope, positionTransform = positionTransform)
    }
}
