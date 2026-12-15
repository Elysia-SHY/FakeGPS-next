package com.kyant.backdrop

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import android.view.View.MeasureSpec
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class LayerCaptureTest {
    @Test fun fullCaptureDrawsContentOnceAndSupportsBitmapSnapshots() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        var draws = 0
        try {
            activity.setContent {
                val backdrop = rememberLayerBackdrop()
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop).drawBehind {
                    draws++
                    drawRect(Color.Red)
                })
            }
            val view = activity.window.decorView
            val spec = MeasureSpec.makeMeasureSpec(400, MeasureSpec.EXACTLY)
            view.measure(spec, spec)
            view.layout(0, 0, 400, 400)
            val node = RenderNode("capture")
            draws = 0
            val canvas = node.beginRecording(view.width, view.height)
            try {
                view.draw(canvas)
            } finally {
                node.endRecording()
            }
            assertEquals(1, draws)

            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            draws = 0
            view.draw(Canvas(image))
            assertEquals(1, draws)
            assertEquals(android.graphics.Color.RED, image.getPixel(view.width / 2, view.height / 2))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
