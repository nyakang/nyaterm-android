// Adapted from compose-miuix-ui example (IosLiquidGlassNavigationBar) — Apache 2.0.

package com.nyakang.nyaterm.ui.floating

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.EdgePeak
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.sensor.rememberDeviceTilt

internal val iosIndicatorSpecular: EdgeStroke =
    EdgeStroke(
        width = 1.dp,
        bevel = 2.0.dp,
        color = Color.White.copy(alpha = 0.12f),
        primary =
            EdgeLightSource(
                x = 0.5f,
                y = -0.3f,
                z = -0.05f,
                color = Color.White,
                intensity = 1f,
            ),
        secondary =
            EdgeLightSource(
                x = 0.5f,
                y = 0.8f,
                z = -0.5f,
                color = Color.White,
                intensity = 0.4f,
            ),
        peak = EdgePeak.Axial,
    )

// Mirrors the miuix-material edge-stroke shader's LIGHT_REF — keep in sync.
private const val LIGHT_REF_X = 0.5f
private const val LIGHT_REF_Y = 0.7f
private const val GRAVITY_DIR_THRESHOLD_SQ = 0.01f // |g_xy| > 0.1, ≈ 6° tilt
private const val GRAVITY_ANGLE_STEP_RAD = (3.0 * PI / 180.0).toFloat()

/** Tracks gravity for the edge lights, with an extra UV-clockwise offset on top. */
@Composable
private fun rememberQuantizedGravityAngle(): State<Float> {
    val tiltState = rememberDeviceTilt()
    return remember(tiltState) {
        derivedStateOf {
            val tilt = tiltState.value
            val magnitudeSquared = tilt.gravityX * tilt.gravityX + tilt.gravityY * tilt.gravityY
            if (magnitudeSquared > GRAVITY_DIR_THRESHOLD_SQ) {
                (atan2(tilt.gravityY, tilt.gravityX) / GRAVITY_ANGLE_STEP_RAD).roundToInt() *
                    GRAVITY_ANGLE_STEP_RAD
            } else {
                (-PI / 2).toFloat()
            }
        }
    }
}

@Composable
internal fun rememberGravityRotatedStroke(
    base: EdgeStroke,
    extraDegrees: Float = 0f,
): State<EdgeStroke> {
    val angle = rememberQuantizedGravityAngle()
    return remember(angle, base, extraDegrees) {
        derivedStateOf {
            val rad = angle.value + (extraDegrees * PI / 180.0).toFloat()
            // Opposing axial lights preserve the old dualPeak sweep as the device tilts.
            val opposite = rad + PI.toFloat()
            base.copy(
                primary =
                    base.primary.copy(
                        x = LIGHT_REF_X + cos(rad),
                        y = LIGHT_REF_Y + sin(rad),
                    ),
                secondary =
                    base.secondary.copy(
                        x = LIGHT_REF_X + cos(opposite),
                        y = LIGHT_REF_Y + sin(opposite),
                    ),
            )
        }
    }
}
