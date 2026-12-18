package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/* A few extra Material icons (Apache 2.0 path data) so we don't ship the whole extended set. */

private val iconCache = HashMap<String, ImageVector>()

private fun svgIcon(name: String, pathData: String): ImageVector = iconCache.getOrPut(name) {
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black)).build()
}

val Icons.Filled.Pause: ImageVector get() = svgIcon("Filled.Pause", "M6,19h4V5H6v14zM14,5v14h4V5h-4z")
val Icons.Filled.SkipNext: ImageVector get() = svgIcon("Filled.SkipNext", "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z")
val Icons.Filled.SkipPrevious: ImageVector get() = svgIcon("Filled.SkipPrevious", "M6,6h2v12L6,18zM9.5,12l8.5,6L18,6z")
val Icons.Filled.Speed: ImageVector get() = svgIcon("Filled.Speed", "M20.38,8.57l-1.23,1.85a8,8 0,0 1,-0.22 7.58L5.07,18a8,8 0,0 1,10.56 -10.43l1.85,-1.23A10,10 0,0 0,3.35 19a2,2 0,0 0,1.72 1h13.85a2,2 0,0 0,1.74 -1,10 10,0 0,0 -0.27,-10.44zM10.59,15.41a2,2 0,0 0,2.83 0l5.66,-8.49 -8.49,5.66a2,2 0,0 0,0 2.83z")
val Icons.Filled.Repeat: ImageVector get() = svgIcon("Filled.Repeat", "M7,7h10v3l4,-4 -4,-4v3H5v6h2V7zM17,17H7v-3l-4,4 4,4v-3h12v-6h-2v4z")
val Icons.Filled.FormatSize: ImageVector get() = svgIcon("Filled.FormatSize", "M9,4v3h5v12h3V7h5V4H9zM3,12h3v7h3v-7h3V9H3v3z")
val Icons.Filled.Palette: ImageVector get() = svgIcon(
    "Filled.Palette",
    "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z"
)
val Icons.Filled.Alarm: ImageVector get() = svgIcon(
    "Filled.Alarm",
    "M22,5.72l-4.6,-3.86 -1.29,1.53 4.6,3.86L22,5.72zM7.88,3.39L6.6,1.86 2,5.71l1.29,1.53 4.59,-3.85zM12.5,8H11v6l4.75,2.85 0.75,-1.23 -4,-2.37V8zM12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z"
)
val Icons.Filled.CloudSync: ImageVector get() = svgIcon(
    "Filled.CloudSync",
    "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM12,18c-2.21,0 -4,-1.79 -4,-4h-2l3,-3 3,3h-2c0,1.1 0.9,2 2,2 0.36,0 0.7,-0.1 1,-0.27l0.74,0.74C13.97,17.79 13.01,18 12,18zM15,17l-3,-3h2c0,-1.1 -0.9,-2 -2,-2 -0.36,0 -0.7,0.1 -1,0.27l-0.74,-0.74C11.03,10.21 11.99,10 13,10c2.21,0 4,1.79 4,4h2l-3,3z"
)
val Icons.Filled.AutoStories: ImageVector get() = svgIcon(
    "Filled.AutoStories",
    "M19,1l-5,5v11l5,-4.5V1zM1,6v14.65c0,0.25 0.25,0.5 0.5,0.5 0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20c1.95,0 4.05,0.4 5.5,1.5V6c-1.45,-1.1 -3.55,-1.5 -5.5,-1.5S2.45,4.9 1,6zM23,19.5V6c-0.6,-0.45 -1.25,-0.75 -2,-1v13.5c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5 -1.7,0 -4.15,0.65 -5.5,1.5v2c1.35,-0.85 3.8,-1.5 5.5,-1.5 1.65,0 3.35,0.3 4.75,1.05 0.1,0.05 0.15,0.05 0.25,0.05 0.25,0 0.5,-0.25 0.5,-0.5v-1.1z"
)
val Icons.Filled.Bedtime: ImageVector get() = svgIcon(
    "Filled.Bedtime",
    "M12.34,2.02C6.59,1.82 2,6.42 2,12c0,5.52 4.48,10 10,10c3.71,0 6.93,-2.02 8.66,-5.02C13.15,16.73 8.57,8.55 12.34,2.02z"
)
val Icons.Filled.Fullscreen: ImageVector get() = svgIcon(
    "Filled.Fullscreen",
    "M7,14H5v5h5v-2H7v-3zM5,10h2V7h3V5H5v5zM17,17h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z"
)
val Icons.Filled.ContentCopy: ImageVector get() = svgIcon(
    "Filled.ContentCopy",
    "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z"
)
