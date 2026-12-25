package com.jobtracker.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Phosphor Icons (MIT licence, https://phosphoricons.com), "duotone" weight: a 20% tinted shape behind the outline.
// Both layers follow the icon tint, so the icons take the theme colour automatically.
object PhIcons {
    private fun duotone(name: String, back: String, front: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 256f, 256f)
            .addPath(pathData = addPathNodes(back), fill = SolidColor(Color.Black), fillAlpha = 0.2f)
            .addPath(pathData = addPathNodes(front), fill = SolidColor(Color.Black))
            .build()

    val HouseLine: ImageVector by lazy {
        duotone(
            "ph-HouseLine",
            "M 152 216 v -64 h -48 v 64 H 40 V 115.5 a 7.9 7.9 0 0 1 2.6 -5.9 l 80 -72.7 a 8 8 0 0 1 10.8 0 l 80 72.7 a 8.3 8.3 0 0 1 2.6 5.9 V 216 Z",
            "M 240 208 h -16 v -92.5 a 15.7 15.7 0 0 0 -5.3 -11.8 l -80 -72.7 a 15.9 15.9 0 0 0 -21.5 0 l -80 72.7 a 16 16 0 0 0 -5.2 11.8 V 208 H 16 a 8 8 0 0 0 0 16 h 224 a 8 8 0 0 0 0 -16 Z M 48 115.5 l 80 -72.7 l 80 72.7 V 208 h -48 v -48 a 16 16 0 0 0 -16 -16 h -32 a 16 16 0 0 0 -16 16 v 48 H 48 Z m 96 92.5 h -32 v -48 h 32 Z"
        )
    }

    val Globe: ImageVector by lazy {
        duotone(
            "ph-Globe",
            "M 32 128 a 96 96 0 1 0 192 0 a 96 96 0 1 0 -192 0 Z",
            "m 225.9 163.2 l 0.3 -1 a 103.7 103.7 0 0 0 0 -68.4 l -0.3 -1 A 104.4 104.4 0 0 0 128 24 a 104.2 104.2 0 0 0 -97.9 68.8 l -0.3 1 a 103.7 103.7 0 0 0 0 68.4 l 0.3 1 A 104.2 104.2 0 0 0 128 232 a 104.2 104.2 0 0 0 97.9 -68.8 Z M 102.5 168 h 51 a 108.6 108.6 0 0 1 -25.5 42.4 a 108.6 108.6 0 0 1 -25.5 -42.4 Z m -4.2 -16 a 126.4 126.4 0 0 1 0 -48 h 59.4 a 127.6 127.6 0 0 1 2.3 24 a 126.8 126.8 0 0 1 -2.3 24 Z M 40 128 a 90.3 90.3 0 0 1 3.3 -24 H 82 a 145 145 0 0 0 0 48 H 43.3 a 90.3 90.3 0 0 1 -3.3 -24 Z m 113.5 -40 h -51 A 108.6 108.6 0 0 1 128 45.6 A 108.6 108.6 0 0 1 153.5 88 Z m 20.5 16 h 38.7 a 88.9 88.9 0 0 1 0 48 H 174 a 145 145 0 0 0 0 -48 Z m 32.4 -16 h -36 a 128.7 128.7 0 0 0 -24.1 -46.1 A 88.6 88.6 0 0 1 206.4 88 Z m -96.7 -46.1 A 128.7 128.7 0 0 0 85.6 88 h -36 a 88.6 88.6 0 0 1 60.1 -46.1 Z M 49.6 168 h 36 a 128.7 128.7 0 0 0 24.1 46.1 A 88.3 88.3 0 0 1 49.6 168 Z m 96.7 46.1 a 128.7 128.7 0 0 0 24.1 -46.1 h 36 a 88.3 88.3 0 0 1 -60.1 46.1 Z"
        )
    }

    val Briefcase: ImageVector by lazy {
        duotone(
            "ph-Briefcase",
            "M 128 152 a 190.3 190.3 0 0 1 -96 -25.7 V 208 a 8 8 0 0 0 8 8 h 176 a 8 8 0 0 0 8 -8 v -81.7 a 191.3 191.3 0 0 1 -96 25.7 Z",
            "M 216 64 h -40 v -8 a 24.1 24.1 0 0 0 -24 -24 h -48 a 24.1 24.1 0 0 0 -24 24 v 8 H 40 a 16 16 0 0 0 -16 16 v 128 a 16 16 0 0 0 16 16 h 176 a 16 16 0 0 0 16 -16 V 80 a 16 16 0 0 0 -16 -16 Z M 96 56 a 8 8 0 0 1 8 -8 h 48 a 8 8 0 0 1 8 8 v 8 H 96 Z m 120 24 v 41.6 a 183.6 183.6 0 0 1 -88 22.4 a 183.6 183.6 0 0 1 -88 -22.4 V 80 Z m 0 128 H 40 v -68.4 a 199.7 199.7 0 0 0 88 20.4 a 199.4 199.4 0 0 0 88 -20.4 V 208 Z m -108 -88 a 8 8 0 0 1 8 -8 h 24 a 8 8 0 0 1 0 16 h -24 a 8 8 0 0 1 -8 -8 Z"
        )
    }

    val Bookmarks: ImageVector by lazy {
        duotone(
            "ph-Bookmarks",
            "M 192 32 H 96 a 8 8 0 0 0 -8 8 v 24 h 72 a 8 8 0 0 1 8 8 v 97.1 l 32 22.9 V 40 a 8 8 0 0 0 -8 -8 Z",
            "M 192 24 H 96 a 16 16 0 0 0 -16 16 v 16 H 64 a 16 16 0 0 0 -16 16 v 152 a 8 8 0 0 0 8 8 a 8.2 8.2 0 0 0 4.7 -1.5 l 51.3 -36.7 l 51.4 36.7 a 7.8 7.8 0 0 0 8.3 0.6 a 8.1 8.1 0 0 0 4.3 -7.1 v -39.3 l 19.4 13.8 a 7.7 7.7 0 0 0 4.6 1.5 a 8 8 0 0 0 8 -8 V 40 a 16 16 0 0 0 -16 -16 Z m -32 184.5 l -43.4 -31 a 7.7 7.7 0 0 0 -4.6 -1.5 a 8.2 8.2 0 0 0 -4.7 1.5 l -43.3 31 V 72 h 96 Z m 32 -32 L 176 165 V 72 a 16 16 0 0 0 -16 -16 H 96 V 40 h 96 Z"
        )
    }

    val MagnifyingGlass: ImageVector by lazy {
        duotone(
            "ph-MagnifyingGlass",
            "M 32 116 a 84 84 0 1 0 168 0 a 84 84 0 1 0 -168 0 Z",
            "m 229.7 218.3 l -43.3 -43.2 a 92.2 92.2 0 1 0 -11.3 11.3 l 43.2 43.3 a 8.2 8.2 0 0 0 11.4 0 a 8.1 8.1 0 0 0 0 -11.4 Z M 40 116 a 76 76 0 1 1 76 76 a 76.1 76.1 0 0 1 -76 -76 Z"
        )
    }

    val Pencil: ImageVector by lazy {
        duotone(
            "ph-Pencil",
            "M 218.3 93.7 L 192 120 l -56 -56 l 26.3 -26.3 a 8 8 0 0 1 11.4 0 l 44.6 44.6 a 8 8 0 0 1 0 11.4 Z",
            "M 224 76.7 L 179.3 32 a 15.9 15.9 0 0 0 -22.6 0 l -120 120 a 15.9 15.9 0 0 0 -4.7 11.3 V 208 a 16 16 0 0 0 16 16 h 44.7 a 15.9 15.9 0 0 0 11.3 -4.7 l 120 -120 a 16.1 16.1 0 0 0 0 -22.6 Z M 51.3 160 L 136 75.3 L 152.7 92 L 68 176.7 Z M 48 179.3 L 76.7 208 H 48 Z m 48 25.4 L 79.3 188 l 84.7 -84.7 l 16.7 16.7 Z m 96 -96 L 147.3 64 L 168 43.3 L 212.7 88 Z"
        )
    }

    val UserCircle: ImageVector by lazy {
        duotone(
            "ph-UserCircle",
            "M 128 32 a 96 96 0 0 0 -64.2 167.4 A 72 72 0 0 1 128 160 a 40 40 0 1 1 40 -40 a 40 40 0 0 1 -40 40 a 72 72 0 0 1 64.2 39.4 A 96 96 0 0 0 128 32 Z",
            "M 232 128 a 104 104 0 1 0 -174.2 76.7 l 1.3 1.2 a 104 104 0 0 0 137.8 0 l 1.3 -1.2 A 103.7 103.7 0 0 0 232 128 Z m -192 0 a 88 88 0 1 1 153.8 58.4 a 79.2 79.2 0 0 0 -36.1 -28.7 a 48 48 0 1 0 -59.4 0 a 79.2 79.2 0 0 0 -36.1 28.7 A 87.6 87.6 0 0 1 40 128 Z m 56 -8 a 32 32 0 1 1 32 32 a 32.1 32.1 0 0 1 -32 -32 Z m -21.9 77.5 a 64 64 0 0 1 107.8 0 a 87.8 87.8 0 0 1 -107.8 0 Z"
        )
    }
}
