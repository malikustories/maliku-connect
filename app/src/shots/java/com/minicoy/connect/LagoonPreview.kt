package com.minicoy.connect.ui.motion

import androidx.compose.ui.graphics.drawscope.DrawScope

/** Opens the theme switch's drawing to the screen pictures. */
internal object LagoonPreview { fun DrawScope.paint(p: Float, t: Float) = drawLagoon(p, t, 0f) }
