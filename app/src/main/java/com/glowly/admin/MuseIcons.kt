package com.glowly.admin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun mv(name: String, w: Float, ds: List<String>): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    ds.forEach { d ->
        b.addPath(
            pathData = addPathNodes(d),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = w,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            fill = null
        )
    }
    return b.build()
}

object MuseIcons {
    val tab_home: ImageVector by lazy {
        mv("tab_home", 1.5f, listOf(
            "M5 20V11.5C5 7.3 8 4.3 12 3c4 1.3 7 4.3 7 8.5V20",
            "M3.8 20h16.4",
            "M12 16.8c-1.5-1.1-2.3-2.1-2.3-3.1 0-.8.6-1.4 1.3-1.4.4 0 .8.2 1 .6.2-.4.6-.6 1-.6.7 0 1.3.6 1.3 1.4 0 1-.8 2-2.3 3.1Z"
        ))
    }
    val tab_orders: ImageVector by lazy {
        mv("tab_orders", 1.5f, listOf(
            "M7 4.5h10c1.4 0 2.5 1.1 2.5 2.5v8.5c0 2.2-1.8 4-4 4H8",
            "M7 4.5c-1.4 0-2.5 1.1-2.5 2.5s1.1 2.5 2.5 2.5h12.5",
            "M8.5 12.5h6M8.5 15.8h4"
        ))
    }
    val tab_customers: ImageVector by lazy {
        mv("tab_customers", 1.5f, listOf(
            "M5.8 12.6c.7-1.6 1.8-2.4 3.2-2.4s2.5.8 3.2 2.4",
            "M12.2 18.6c.7-1.6 1.8-2.4 3.2-2.4s2.5.8 3.2 2.4",
            "M3.8 9a5.2 5.2 0 1 0 10.4 0a5.2 5.2 0 1 0 -10.4 0",
            "M10.2 15a5.2 5.2 0 1 0 10.4 0a5.2 5.2 0 1 0 -10.4 0",
            "M7.3 7.8a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0",
            "M13.7 13.8a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0"
        ))
    }
    val tab_products: ImageVector by lazy {
        mv("tab_products", 1.5f, listOf(
            "M10 3.5h4M10.8 3.5v3h2.4v-3",
            "M8.2 6.5h7.6c1 1.2 1.7 2.8 1.7 4.7v7.3c0 1.4-1.1 2.5-2.5 2.5H9c-1.4 0-2.5-1.1-2.5-2.5v-7.3c0-1.9.7-3.5 1.7-4.7Z",
            "m12 11 1.6 2L12 15.2 10.4 13 12 11Z"
        ))
    }
    val tab_ideas: ImageVector by lazy {
        mv("tab_ideas", 1.5f, listOf(
            "M15.8 4.2A7.4 7.4 0 1 0 19.8 15 8.6 8.6 0 0 1 15.8 4.2Z",
            "M12 15.8c-1.3-1-2-1.9-2-2.8 0-.7.5-1.2 1.1-1.2.4 0 .7.2.9.5.2-.3.5-.5.9-.5.6 0 1.1.5 1.1 1.2 0 .9-.7 1.8-2 2.8Z"
        ))
    }
    val bell: ImageVector by lazy {
        mv("bell", 1.6f, listOf(
            "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2.5h-15L6 16Z",
            "M10 21a2.2 2.2 0 0 0 4 0"
        ))
    }
    val search: ImageVector by lazy {
        mv("search", 1.6f, listOf(
            "m20 20-4.3-4.3",
            "M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0"
        ))
    }
    val back: ImageVector by lazy {
        mv("back", 1.6f, listOf(
            "m9 5 7 7-7 7"
        ))
    }
    val fwd: ImageVector by lazy {
        mv("fwd", 1.6f, listOf(
            "m15 5-7 7 7 7"
        ))
    }
    val edit: ImageVector by lazy {
        mv("edit", 1.6f, listOf(
            "M4 20h4L19.5 8.5a2.1 2.1 0 0 0-3-3L5 17v3Z",
            "m14.5 6.5 3 3"
        ))
    }
    val call: ImageVector by lazy {
        mv("call", 1.6f, listOf(
            "M5 4h4l1.5 4.5L8 10a12 12 0 0 0 6 6l1.5-2.5L20 15v4a2 2 0 0 1-2.2 2A17 17 0 0 1 3 6.2 2 2 0 0 1 5 4Z"
        ))
    }
    val chat: ImageVector by lazy {
        mv("chat", 1.6f, listOf(
            "M12 4a8 8 0 0 0-6.9 12L4 20l4.2-1.1A8 8 0 1 0 12 4Z",
            "M8.5 10.5c.5 2.5 2.5 4.5 5 5l1-1.5 2.5 1"
        ))
    }
    val pin: ImageVector by lazy {
        mv("pin", 1.6f, listOf(
            "M9 4h6l-.8 6 2.8 3H7l2.8-3L9 4Z",
            "M12 13v7"
        ))
    }
    val camera: ImageVector by lazy {
        mv("camera", 1.6f, listOf(
            "M8.5 7 10 4.5h4L15.5 7",
            "M8.4 13.5a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0 -7.2 0",
            "M7 7h10a3.5 3.5 0 0 1 3.5 3.5v6a3.5 3.5 0 0 1 -3.5 3.5h-10a3.5 3.5 0 0 1 -3.5 -3.5v-6a3.5 3.5 0 0 1 3.5 -3.5z"
        ))
    }
    val trash: ImageVector by lazy {
        mv("trash", 1.6f, listOf(
            "M4 7h16M9 7V4.5h6V7m-8 0 1 13h8l1-13"
        ))
    }
    val check: ImageVector by lazy {
        mv("check", 1.6f, listOf(
            "m4.5 12.5 5 5 10-11"
        ))
    }
    val truck: ImageVector by lazy {
        mv("truck", 1.6f, listOf(
            "M3 7h11v9H3zM14 10h4l3 3v3h-7",
            "M5.2 18a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0",
            "M15.2 18a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0"
        ))
    }
    val tag: ImageVector by lazy {
        mv("tag", 1.6f, listOf(
            "M4 4h7l9 9-7 7-9-9V4Z",
            "M6.9 8.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0"
        ))
    }
    val cloud: ImageVector by lazy {
        mv("cloud", 1.6f, listOf(
            "M7 18a4.5 4.5 0 0 1-.4-9A6 6 0 0 1 18 10.5 3.8 3.8 0 0 1 17.5 18H7Z",
            "m9.5 14 2 2 3.5-4"
        ))
    }
    val download: ImageVector by lazy {
        mv("download", 1.6f, listOf(
            "M12 4v11m0 0 4-4m-4 4-4-4",
            "M4.5 19.5h15"
        ))
    }
    val send: ImageVector by lazy {
        mv("send", 1.6f, listOf(
            "M4 12 20 4l-4.5 16-3.7-6.3L4 12Z",
            "M11.8 13.7 20 4"
        ))
    }
    val mic: ImageVector by lazy {
        mv("mic", 1.6f, listOf(
            "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21",
            "M12 3.5h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3z"
        ))
    }
    val plus: ImageVector by lazy {
        mv("plus", 1.6f, listOf(
            "M12 5v14M5 12h14"
        ))
    }
    val copy: ImageVector by lazy {
        mv("copy", 1.6f, listOf(
            "M15.5 8.5v-2a2 2 0 0 0-2-2h-7a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h2",
            "M11 8.5h6a2.5 2.5 0 0 1 2.5 2.5v6a2.5 2.5 0 0 1 -2.5 2.5h-6a2.5 2.5 0 0 1 -2.5 -2.5v-6a2.5 2.5 0 0 1 2.5 -2.5z"
        ))
    }
    val gem: ImageVector by lazy {
        mv("gem", 1.6f, listOf(
            "M7 4h10l3.5 5L12 20 3.5 9 7 4Z",
            "M3.5 9h17M12 20 8.5 9 12 4l3.5 5L12 20"
        ))
    }
    val gear: ImageVector by lazy {
        mv("gear", 1.6f, listOf(
            "M12 3.5v3M12 17.5v3M3.5 12h3M17.5 12h3M6 6l2.1 2.1M15.9 15.9 18 18M18 6l-2.1 2.1M8.1 15.9 6 18",
            "M8.8 12a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0"
        ))
    }
    val menu: ImageVector by lazy {
        mv("menu", 1.6f, listOf(
            "M5 7h14M5 12h14M5 17h9"
        ))
    }
    val x: ImageVector by lazy {
        mv("x", 1.6f, listOf(
            "m6 6 12 12M18 6 6 18"
        ))
    }
}