@file:OptIn(org.jetbrains.compose.resources.InternalResourceApi::class)

package matrixtalk.shared.generated.resources

import kotlin.OptIn
import kotlin.String
import kotlin.collections.MutableMap
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.InternalResourceApi

private object CommonMainFont0 {
  public val Inter_Bold: FontResource by 
      lazy { init_Inter_Bold() }

  public val Inter_Medium: FontResource by 
      lazy { init_Inter_Medium() }

  public val Inter_Regular: FontResource by 
      lazy { init_Inter_Regular() }

  public val Inter_SemiBold: FontResource by 
      lazy { init_Inter_SemiBold() }
}

@InternalResourceApi
internal fun _collectCommonMainFont0Resources(map: MutableMap<String, FontResource>) {
  map.put("Inter_Bold", CommonMainFont0.Inter_Bold)
  map.put("Inter_Medium", CommonMainFont0.Inter_Medium)
  map.put("Inter_Regular", CommonMainFont0.Inter_Regular)
  map.put("Inter_SemiBold", CommonMainFont0.Inter_SemiBold)
}

internal val Res.font.Inter_Bold: FontResource
  get() = CommonMainFont0.Inter_Bold

private fun init_Inter_Bold(): FontResource = org.jetbrains.compose.resources.FontResource(
  "font:Inter_Bold",
    setOf(
      org.jetbrains.compose.resources.ResourceItem(setOf(),
    "composeResources/matrixtalk.shared.generated.resources/font/Inter-Bold.ttf", -1, -1),
    )
)

internal val Res.font.Inter_Medium: FontResource
  get() = CommonMainFont0.Inter_Medium

private fun init_Inter_Medium(): FontResource = org.jetbrains.compose.resources.FontResource(
  "font:Inter_Medium",
    setOf(
      org.jetbrains.compose.resources.ResourceItem(setOf(),
    "composeResources/matrixtalk.shared.generated.resources/font/Inter-Medium.ttf", -1, -1),
    )
)

internal val Res.font.Inter_Regular: FontResource
  get() = CommonMainFont0.Inter_Regular

private fun init_Inter_Regular(): FontResource = org.jetbrains.compose.resources.FontResource(
  "font:Inter_Regular",
    setOf(
      org.jetbrains.compose.resources.ResourceItem(setOf(),
    "composeResources/matrixtalk.shared.generated.resources/font/Inter-Regular.ttf", -1, -1),
    )
)

internal val Res.font.Inter_SemiBold: FontResource
  get() = CommonMainFont0.Inter_SemiBold

private fun init_Inter_SemiBold(): FontResource = org.jetbrains.compose.resources.FontResource(
  "font:Inter_SemiBold",
    setOf(
      org.jetbrains.compose.resources.ResourceItem(setOf(),
    "composeResources/matrixtalk.shared.generated.resources/font/Inter-SemiBold.ttf", -1, -1),
    )
)
